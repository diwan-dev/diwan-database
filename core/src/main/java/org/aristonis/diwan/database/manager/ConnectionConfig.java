// --- about start ---
// desc: Holds the typed settings of one named connection, with every secret masked in text forms.
// outline: builder, mask, name, driver, url, source, timeZone, lockWaitMillis, readConfig,
// toString
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.database.exception.DatabaseConfigException;

/**
 * The typed settings of one named connection.
 *
 * <p>Instances are immutable and safe to share between threads. The typed settings are copied
 * when the config is built. The driver-specific options stay in the {@link ConfigSource} the
 * config was read from, see {@link #source()}. Every string form masks the password and the
 * password inside a URL, and lists the names of the options without their values, so a config can
 * be logged and put in an exception message.
 */
public final class ConnectionConfig {

    /** The text shown in place of a secret. */
    public static final String MASK = "***";

    private static final String TIMEZONE_OPTION = "timezone";
    private static final String LOCK_WAIT_OPTION = "lock_wait";
    // The value may be sent to a database as text, so it must not be able to carry SQL.
    private static final Pattern TIME_ZONE_VALUE = Pattern.compile("[A-Za-z0-9/_+:-]+");
    private static final String TIME_ZONE_CHARACTERS_REASON = "may hold only letters, digits and / _ + - :";
    private static final String TIME_ZONE_NAME_REASON = "must name a time zone, a short id or a whole-minute offset";
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int MAX_PORT = 65_535;
    private static final int MIN_LOCK_WAIT_MILLIS = 1;
    // The lookbehind starts a match only at the start of a parameter name, which keeps the scan linear.
    private static final Pattern URL_SECRET = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_.-])([A-Za-z0-9_.-]*(?:password|passwd|pwd|secret|token))=[^&;\\s]*");
    // The password runs to the last @ before a query parameter starts, so it may hold / ? and #.
    private static final Pattern URL_USER_INFO = Pattern.compile(
            "(?<=://)([^/:@\\s]*):(?:(?!\\?[\\w.-]+=)\\S)*@");
    private static final Pattern URL_ALONE = Pattern.compile(
            "(?i)\\s*+(?:jdbc:|[a-z][a-z0-9+.-]*+://)");
    // Unlike URL_SECRET, white space does not end the value: nothing but the URL can follow it.
    private static final Pattern URL_ALONE_SECRET = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_.-])[A-Za-z0-9_.-]*(?:password|passwd|pwd|secret|token)=([^&;]*)");
    // An earlier @ ends the password only when host/path?name= follows it, so that an @ in a query
    // parameter stays readable. Otherwise the password runs to the very last @.
    private static final Pattern URL_ALONE_USER_INFO = Pattern.compile(
            "(?s)([^/:@]*+:)(?:.*(?=@[\\w.,:\\[\\]%-]+/[^?@\\s]*\\?[\\w.-]+=)|.*(?=@))");


    private final String name;
    private final String driver;
    private final String url;
    private final String host;
    private final Integer port;
    private final String database;
    private final String username;
    private final String password;
    private final String prefix;
    private final boolean isStrictTransactions;
    private final boolean isThreadBoundTransactions;
    private final ConfigSource source;
    private final SortedSet<String> optionNames;
    private final ReadSide read;

    private ConnectionConfig(Builder builder) {
        this.name = builder.name;
        this.driver = builder.driver;
        this.url = builder.url;
        this.host = builder.host;
        this.port = builder.port;
        this.database = builder.database;
        this.username = builder.username;
        this.password = builder.password;
        this.prefix = builder.prefix;
        this.isStrictTransactions = builder.isStrictTransactions;
        this.isThreadBoundTransactions = builder.isThreadBoundTransactions;
        this.source = builder.source;
        this.optionNames = builder.optionNames;
        this.read = builder.read;
    }

    /**
     * Starts a config for a connection.
     *
     * @param name the connection name, never {@code null} or blank
     * @return a new builder, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DatabaseConfigException with code {@code INVALID_CONFIG} if {@code name} is blank
     */
    static Builder builder(String name) {
        return new Builder(name);
    }

    /**
     * Replaces the secrets in a text with {@link #MASK}.
     *
     * <p>Masks the value of every parameter whose name ends in {@code password}, {@code passwd},
     * {@code pwd}, {@code secret} or {@code token}, such as {@code sslpassword=}, and the password
     * of a {@code scheme://user:password@host} URL. Use it before a URL goes into a message or a
     * log.
     *
     * <p>A text that starts with {@code jdbc:} or {@code scheme://} is taken as a URL on its own,
     * and more is hidden when in doubt: a parameter value runs to the next {@code &} or
     * {@code ;}, white space included, and the user-info password may hold any character. It ends
     * at the last {@code @}, or at an earlier one that {@code host/path?name=} follows. In any
     * other text a parameter value also ends at white space, and a user-info password holds no
     * white space and ends at the last {@code @} before a query parameter.
     *
     * @param text the text, or {@code null}
     * @return the masked text, or {@code null} when {@code text} is {@code null}
     */
    public static String mask(String text) {
        if (text == null) {
            return null;
        }
        if (URL_ALONE.matcher(text).lookingAt()) {
            return maskUrlAlone(text);
        }
        String withoutKeyed = URL_SECRET.matcher(text).replaceAll("$1=" + MASK);
        return URL_USER_INFO.matcher(withoutKeyed).replaceAll("$1:" + MASK + "@");
    }

    // Every span is found in the original text before any is replaced: a replacement could remove
    // the @ or the parameter name that another rule needs.
    private static String maskUrlAlone(String url) {
        List<int[]> secrets = new ArrayList<>();
        Matcher keyed = URL_ALONE_SECRET.matcher(url);
        while (keyed.find()) {
            secrets.add(new int[] {keyed.start(1), keyed.end(1)});
        }
        // Tried at the first :// only, because a retry at every later one is quadratic.
        int scheme = url.indexOf("://");
        if (scheme >= 0) {
            Matcher userInfo = URL_ALONE_USER_INFO.matcher(url).region(scheme + 3, url.length());
            if (userInfo.lookingAt()) {
                secrets.add(new int[] {userInfo.end(1), userInfo.end()});
            }
        }
        // Covers a second URL held in a parameter, such as a proxy address.
        Matcher nested = URL_USER_INFO.matcher(url);
        while (nested.find()) {
            secrets.add(new int[] {nested.end(1) + 1, nested.end() - 1});
        }
        return replaceSpans(url, secrets);
    }

    private static String replaceSpans(String text, List<int[]> spans) {
        spans.sort(Comparator.comparingInt(span -> span[0]));
        StringBuilder out = new StringBuilder();
        int copied = 0;
        int index = 0;
        while (index < spans.size()) {
            int start = spans.get(index)[0];
            int end = spans.get(index)[1];
            for (index++; index < spans.size() && spans.get(index)[0] <= end; index++) {
                end = Math.max(end, spans.get(index)[1]);
            }
            out.append(text, copied, start).append(MASK);
            copied = end;
        }
        return out.append(text, copied, text.length()).toString();
    }

    /**
     * Returns the connection name.
     *
     * @return the name, never {@code null}
     */
    public String name() {
        return name;
    }

    /**
     * Returns the driver name that selects the {@link Connector}.
     *
     * @return the driver name, never {@code null} or blank
     */
    public String driver() {
        return driver;
    }

    /**
     * Returns the JDBC URL, when one was configured.
     *
     * @return the URL, which may hold a password, so mask it with {@link #mask(String)} before
     *     logging; empty when none was set
     */
    public Optional<String> url() {
        return Optional.ofNullable(url);
    }

    /**
     * Returns the host name.
     *
     * @return the host, empty when none was set
     */
    public Optional<String> host() {
        return Optional.ofNullable(host);
    }

    /**
     * Returns the port.
     *
     * @return the port between 1 and 65535, empty when none was set
     */
    public OptionalInt port() {
        return port == null ? OptionalInt.empty() : OptionalInt.of(port);
    }

    /**
     * Returns the database name or file path.
     *
     * @return the database, empty when none was set
     */
    public Optional<String> database() {
        return Optional.ofNullable(database);
    }

    /**
     * Returns the user name.
     *
     * @return the user name, empty when none was set
     */
    public Optional<String> username() {
        return Optional.ofNullable(username);
    }

    /**
     * Returns the password.
     *
     * @return the password in clear text, empty when none was set; never log it
     */
    public Optional<String> password() {
        return Optional.ofNullable(password);
    }

    /**
     * Returns the table prefix.
     *
     * @return the prefix, empty string when none was set
     */
    public String prefix() {
        return prefix;
    }

    /**
     * Returns whether the connection runs in strict transaction mode.
     *
     * @return {@code true} by default
     */
    public boolean strictTransactions() {
        return isStrictTransactions;
    }

    /**
     * Returns whether a root transaction binds the thread that opened it.
     *
     * @return {@code true} by default
     */
    public boolean threadBoundTransactions() {
        return isThreadBoundTransactions;
    }

    /**
     * Returns the config source this connection was read from.
     *
     * <p>It is the source given to {@link DatabaseConfig#from(ConfigSource)}. A connector reads
     * its driver-specific options from it with the typed getters of {@link ConfigSource}, using
     * the full key {@code DatabaseConfig.CONNECTIONS + "." + name() + "." + option}. The source
     * must not change after {@code from}, because a connector reads it again at connect time.
     * The source may hold secrets, so treat a {@code ConnectionConfig} as a secret holder and
     * never serialize or log its source; {@link #toString()} is safe.
     *
     * @return the source, never {@code null}
     */
    public ConfigSource source() {
        return source;
    }

    /**
     * Returns the time zone named by the {@code timezone} option.
     *
     * <p>The value is read from the source as it is stored, with no trimming, and is read as a
     * region id, a short id such as {@code EST}, or a fixed offset. An empty or blank text is a
     * value and fails the check like any other text that names no zone. An offset with seconds is
     * refused.
     *
     * @return the zone, empty when the option is missing or stored as null
     * @throws DatabaseConfigException if the value holds other characters, names no zone, or is an
     *     offset with seconds
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the source
     *     cannot return the stored value as text
     */
    public Optional<ZoneId> timeZone() {
        Optional<String> raw = source.getString(optionKey(TIMEZONE_OPTION));
        if (!raw.isPresent()) {
            return Optional.empty();
        }
        String id = raw.get();
        if (!TIME_ZONE_VALUE.matcher(id).matches()) {
            throw timeZoneFailure(TIME_ZONE_CHARACTERS_REASON);
        }
        ZoneId zone = parseZone(id);
        if (zone.normalized() instanceof ZoneOffset
                && ((ZoneOffset) zone.normalized()).getTotalSeconds() % SECONDS_PER_MINUTE != 0) {
            throw timeZoneFailure(TIME_ZONE_NAME_REASON);
        }
        return Optional.of(zone);
    }

    /**
     * Returns how long the driver waits for a lock, from the {@code lock_wait} option.
     *
     * <p>The value is a whole number of milliseconds from 1 to 2147483647, read with
     * {@link ConfigSource#getLong(String)}.
     *
     * @return the wait in milliseconds, empty when the option is missing or stored as null
     * @throws DatabaseConfigException if the number is zero, negative or above 2147483647; the
     *     message names the connection and the key, never the value
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the stored
     *     value is not a whole number
     */
    public OptionalLong lockWaitMillis() {
        Optional<Long> raw = source.getLong(optionKey(LOCK_WAIT_OPTION));
        if (!raw.isPresent()) {
            return OptionalLong.empty();
        }
        long millis = raw.get();
        if (millis < MIN_LOCK_WAIT_MILLIS || millis > Integer.MAX_VALUE) {
            throw new DatabaseConfigException("Connection [" + name + "] option " + LOCK_WAIT_OPTION
                    + " must be between " + MIN_LOCK_WAIT_MILLIS + " and " + Integer.MAX_VALUE
                    + " milliseconds", name, LOCK_WAIT_OPTION);
        }
        return OptionalLong.of(millis);
    }

    private String optionKey(String option) {
        return DatabaseConfig.CONNECTIONS + "." + name + "." + option;
    }

    // The JDK message quotes the value, so the failure is replaced rather than kept as the cause.
    private ZoneId parseZone(String id) {
        try {
            return ZoneId.of(id, ZoneId.SHORT_IDS);
        } catch (DateTimeException unknownZone) {
            throw timeZoneFailure(TIME_ZONE_NAME_REASON);
        }
    }

    private DatabaseConfigException timeZoneFailure(String reason) {
        return new DatabaseConfigException("Connection [" + name + "] option " + TIMEZONE_OPTION + " "
                + reason, name, TIMEZONE_OPTION);
    }

    /**
     * Returns the read side settings.
     *
     * @return the read side, empty when reads use the write side settings
     */
    public Optional<ReadSide> read() {
        return Optional.ofNullable(read);
    }

    /**
     * Returns this config with the read side values laid over it.
     *
     * <p>The base URL is kept only when the read side sets none of URL, host, port and database; a
     * read URL replaces it. The returned config has no read side of its own. It keeps the name
     * and the source of this config, so a connector reads the driver-specific options of a read
     * side at {@code DatabaseConfig.CONNECTIONS + "." + name() + "." + option}, never under
     * {@code read.}.
     *
     * @return the config for the read connection, empty when no read side is set
     */
    public Optional<ConnectionConfig> readConfig() {
        if (read == null) {
            return Optional.empty();
        }
        Builder merged = new Builder(name);
        merged.driver = driver;
        merged.host = read.host().orElse(host);
        merged.port = read.port().isPresent() ? Integer.valueOf(read.port().getAsInt()) : port;
        merged.database = read.database().orElse(database);
        merged.username = read.username().orElse(username);
        merged.password = read.password().orElse(password);
        boolean isLocationOverridden = read.host().isPresent() || read.port().isPresent()
                || read.database().isPresent();
        merged.url = read.url().orElse(isLocationOverridden ? null : url);
        merged.prefix = prefix;
        merged.isStrictTransactions = isStrictTransactions;
        merged.isThreadBoundTransactions = isThreadBoundTransactions;
        merged.source = source;
        merged.optionNames = optionNames;
        return Optional.of(new ConnectionConfig(merged));
    }

    /**
     * Describes the config with every secret masked.
     *
     * @return the description with the option names only, never a password or an option value
     */
    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("ConnectionConfig{name=").append(name);
        out.append(", driver=").append(driver);
        append(out, "url", mask(url));
        append(out, "host", host);
        append(out, "port", port == null ? null : port.toString());
        append(out, "database", database);
        append(out, "username", username);
        append(out, "password", password == null ? null : MASK);
        out.append(", prefix=").append(prefix);
        out.append(", strictTransactions=").append(isStrictTransactions);
        out.append(", threadBoundTransactions=").append(isThreadBoundTransactions);
        out.append(", options=").append(optionNames);
        if (read != null) {
            out.append(", read=").append(read);
        }
        return out.append('}').toString();
    }

    static void requirePort(String name, String key, int port) {
        if (port < 1 || port > MAX_PORT) {
            throw new DatabaseConfigException(
                    "Connection [" + name + "] " + key + " must be between 1 and " + MAX_PORT, name, key);
        }
    }

    private static void append(StringBuilder out, String label, String value) {
        if (value != null) {
            out.append(", ").append(label).append('=').append(value);
        }
    }

    /**
     * Collects the settings of a {@link ConnectionConfig}.
     *
     * <p>A builder is not thread-safe. Each setter returns the builder.
     */
    static final class Builder {

        private final String name;
        private String driver;
        private String url;
        private String host;
        private Integer port;
        private String database;
        private String username;
        private String password;
        private String prefix = "";
        private boolean isStrictTransactions = true;
        private boolean isThreadBoundTransactions = true;
        private ReadSide read;
        private ConfigSource source;
        private SortedSet<String> optionNames = Collections.unmodifiableSortedSet(new TreeSet<>());

        private Builder(String name) {
            Objects.requireNonNull(name, "name");
            if (name.trim().isEmpty()) {
                throw new DatabaseConfigException("name must not be blank", null, null);
            }
            this.name = name;
        }

        /**
         * Sets the driver name.
         *
         * @param driver the driver name, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code driver} is {@code null}
         */
        public Builder driver(String driver) {
            this.driver = Objects.requireNonNull(driver, "driver");
            return this;
        }

        /**
         * Sets the JDBC URL.
         *
         * @param url the URL, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code url} is {@code null}
         */
        public Builder url(String url) {
            this.url = Objects.requireNonNull(url, "url");
            return this;
        }

        /**
         * Sets the host.
         *
         * @param host the host, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code host} is {@code null}
         */
        public Builder host(String host) {
            this.host = Objects.requireNonNull(host, "host");
            return this;
        }

        /**
         * Sets the port.
         *
         * @param port the port, from 1 to 65535
         * @return this builder
         * @throws DatabaseConfigException if the port is out of range
         */
        public Builder port(int port) {
            requirePort(name, "port", port);
            this.port = port;
            return this;
        }

        /**
         * Sets the database name or file path.
         *
         * @param database the database, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code database} is {@code null}
         */
        public Builder database(String database) {
            this.database = Objects.requireNonNull(database, "database");
            return this;
        }

        /**
         * Sets the user name.
         *
         * @param username the user name, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code username} is {@code null}
         */
        public Builder username(String username) {
            this.username = Objects.requireNonNull(username, "username");
            return this;
        }

        /**
         * Sets the password.
         *
         * @param password the password, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code password} is {@code null}
         */
        public Builder password(String password) {
            this.password = Objects.requireNonNull(password, "password");
            return this;
        }

        /**
         * Sets the table prefix.
         *
         * @param prefix the prefix, never {@code null}; default empty
         * @return this builder
         * @throws NullPointerException if {@code prefix} is {@code null}
         */
        public Builder prefix(String prefix) {
            this.prefix = Objects.requireNonNull(prefix, "prefix");
            return this;
        }

        /**
         * Sets strict transaction mode.
         *
         * @param strictTransactions {@code true} for strict mode, the default
         * @return this builder
         */
        public Builder strictTransactions(boolean strictTransactions) {
            this.isStrictTransactions = strictTransactions;
            return this;
        }

        /**
         * Sets whether a root transaction binds the thread that opened it.
         *
         * @param threadBoundTransactions {@code true} to bind the thread, the default
         * @return this builder
         */
        public Builder threadBoundTransactions(boolean threadBoundTransactions) {
            this.isThreadBoundTransactions = threadBoundTransactions;
            return this;
        }

        /**
         * Sets the source the config reads its driver-specific options from.
         *
         * @param source the source, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code source} is {@code null}
         */
        Builder source(ConfigSource source) {
            this.source = Objects.requireNonNull(source, "source");
            return this;
        }

        /**
         * Sets the names of the driver-specific options, for the string form only.
         *
         * @param names the option names, never {@code null}; copied into an immutable sorted set
         * @return this builder
         * @throws NullPointerException if {@code names} is {@code null}
         */
        Builder optionNames(SortedSet<String> names) {
            Objects.requireNonNull(names, "names");
            this.optionNames = Collections.unmodifiableSortedSet(new TreeSet<>(names));
            return this;
        }

        /**
         * Sets the read side settings, replacing an earlier call.
         *
         * @param side the callback that fills the read side builder, never {@code null}; a side
         *     with no value set clears the read side
         * @return this builder
         * @throws NullPointerException if {@code side} is {@code null}
         */
        public Builder read(Consumer<ReadSide.Builder> side) {
            Objects.requireNonNull(side, "side");
            ReadSide.Builder sideBuilder = new ReadSide.Builder(name);
            side.accept(sideBuilder);
            ReadSide built = sideBuilder.build();
            this.read = built.isEmpty() ? null : built;
            return this;
        }

        /**
         * Builds the config.
         *
         * @return the config, never {@code null}
         * @throws NullPointerException if no source was set
         * @throws DatabaseConfigException if the driver is missing or blank
         */
        public ConnectionConfig build() {
            Objects.requireNonNull(source, "source");
            if (driver == null || driver.trim().isEmpty()) {
                throw new DatabaseConfigException("Connection [" + name + "] needs a driver", name, "driver");
            }
            return new ConnectionConfig(this);
        }
    }
}
