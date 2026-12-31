// --- about start ---
// desc: Reads the typed settings of one named connection, with every secret masked in text forms.
// outline: MASK, key, option, mask, name, driver, url, host, port, database, username, password,
//   prefix, strictTransactions, threadBoundTransactions, timeZone, lockWaitMillis,
//   readConfig, toString
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;

/**
 * The typed settings of one named connection.
 *
 * <p>Instances are immutable and safe to share between threads. Nothing is copied: each getter
 * reads its value from the {@link ConfigSource} and checks it on that call, so a wrong value fails
 * where it is used. A setting that is not set is empty, and no default is applied here. Every
 * string form masks the password and the password inside a URL, and lists the names of the options
 * without their values, so a config can be logged and put in an exception message.
 */
public final class ConnectionConfig {

    /** The text shown in place of a secret. */
    public static final String MASK = "***";

    // The settings of every connection; any other name is a driver option.
    private static final List<String> CORE_KEYS = Collections.unmodifiableList(Arrays.asList(
            "driver", "url", "host", "port", "database", "username", "password", "prefix",
            "strict_transactions", "thread_bound_transactions"));
    private static final List<String> READ_SIDE_KEYS = Collections.unmodifiableList(
            Arrays.asList("host", "port", "database", "username", "password", "url"));
    private static final String READ_KEY = "read";
    // The value may be sent to a database as text, so it must not be able to carry SQL.
    private static final Pattern TIME_ZONE_VALUE = Pattern.compile("[A-Za-z0-9/_+:-]+");
    private static final String TIME_ZONE_NAME_REASON =
            "must name a time zone, a short id or a whole-minute offset";
    private static final Map<String, String> SHORT_ZONE_IDS = shortZoneIds();
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int MAX_PORT = 65_535;
    // The lookbehind starts a match only at the start of a parameter name, which keeps the scan linear.
    private static final Pattern URL_SECRET = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_.-])"
                    + "([A-Za-z0-9_.-]*(?:password|passwd|pwd|secret|token))=[^&\\s]*");
    // The password runs to the last @ before a query parameter starts, so it may hold / ? and #.
    private static final Pattern URL_USER_INFO = Pattern.compile(
            "(?<=://)([^/:@\\s]*):(?:(?!\\?[\\w.-]+=)\\S)*@");
    private static final Pattern URL_ALONE = Pattern.compile(
            "(?i)\\s*+(?:jdbc:|[a-z][a-z0-9+.-]*+://)");
    // Unlike URL_SECRET, white space does not end the value: nothing but the URL can follow it.
    private static final Pattern URL_ALONE_SECRET = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_.-])[A-Za-z0-9_.-]*(?:password|passwd|pwd|secret|token)=([^&]*)");
    // An earlier @ ends the password only when host/path?name= follows it, so that an @ in a query
    // parameter stays readable. Otherwise the password runs to the very last @.
    private static final Pattern URL_ALONE_USER_INFO = Pattern.compile(
            "(?s)([^/:@]*+:)(?:.*(?=@[\\w.,:\\[\\]%-]+/[^?@\\s]*\\?[\\w.-]+=)|.*(?=@))");


    private final String name;
    private final ConfigSource source;
    private final boolean isReadView;

    ConnectionConfig(String name, ConfigSource source) {
        this(name, source, false);
        if (name.trim().isEmpty()) {
            String key = DatabaseConfig.CONNECTIONS + "." + name;
            throw ConnectionErrors.invalidConfig(name, key, "has a blank connection name");
        }
    }

    private ConnectionConfig(String name, ConfigSource source, boolean isReadView) {
        this.name = name;
        this.source = source;
        this.isReadView = isReadView;
    }

    /**
     * Returns the full key a setting is read from, to read it and to name it in an error.
     *
     * <p>It is {@code database.connections.<name>.<option>}. In the config that
     * {@link #readConfig()} returns, it is {@code database.connections.<name>.read.<option>} when
     * the read group sets that option to a value or to a list or group that is not empty.
     *
     * @param option the setting name, never {@code null}
     * @return the key, never {@code null}
     * @throws NullPointerException if {@code option} is {@code null}
     */
    public String key(String option) {
        Objects.requireNonNull(option, "option");
        return isReadView && isSetInRead(option) ? readKey(option) : writeKey(option);
    }

    /**
     * Reads one setting of this connection, such as a driver option.
     *
     * @param <T> the type of the value
     * @param option the setting name, never {@code null}
     * @param type a type that {@link ConfigSource#get(String, Class)} converts to, never
     *     {@code null}
     * @return the value under {@link #key(String)}, empty when it is missing, stored as null or an
     *     empty list or group; empty too for {@code url} in the read view when the read side sets
     *     its own host, port or database
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the stored
     *     value is a list or group that is not empty, or cannot be converted to {@code type}
     */
    public <T> Optional<T> option(String option, Class<T> type) {
        String key = key(option);
        if ("url".equals(option) && isUrlReplaced()) {
            return Optional.empty();
        }
        // The source reads a list or group as not set, which would silently drop a written setting.
        if (!source.keys(key).isEmpty()) {
            throw new DiwanContractsConfigValueInvalidException(key, type);
        }
        return source.get(key, type);
    }

    private String writeKey(String option) {
        return DatabaseConfig.CONNECTIONS + "." + name + "." + option;
    }

    private String readKey(String option) {
        return writeKey(READ_KEY) + "." + option;
    }

    // A group or list reads as no value, so its children count too.
    static boolean isSet(ConfigSource source, String key) {
        return source.get(key).isPresent() || !source.keys(key).isEmpty();
    }

    private boolean isSetInRead(String option) {
        return isSet(source, readKey(option));
    }

    // A read side that names its own server or database must not be sent to the write side's URL.
    private boolean isUrlReplaced() {
        return isReadView && !isSetInRead("url")
                && (isSetInRead("host") || isSetInRead("port") || isSetInRead("database"));
    }

    private DatabaseConfigException refused(String option, String reason) {
        return ConnectionErrors.invalidConfig(name, key(option), reason);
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
     * and more is hidden when in doubt: a parameter value runs to the next {@code &}, {@code ;}
     * and white space included, and the user-info password may hold any character. It ends
     * at the last {@code @}, or at an earlier one that {@code host/path?name=} follows. In any
     * other text a parameter value also ends at white space, though not at {@code ;}, and a
     * user-info password holds no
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
     * @throws DatabaseConfigException if the driver is blank
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the driver is
     *     not set or is a list or group
     */
    public String driver() {
        String driver = option("driver", String.class)
                .orElseGet(() -> source.require(key("driver")));
        if (driver.trim().isEmpty()) {
            throw refused("driver", "must name a driver");
        }
        return driver;
    }

    /**
     * Returns the JDBC URL, when one was configured.
     *
     * <p>In the config of a read side the URL of the connection is left out when the read side
     * sets its own host, port or database and no URL.
     *
     * @return the URL, which may hold a password, so mask it with {@link #mask(String)} before
     *     logging; empty when none was set
     * @throws DatabaseConfigException if the URL is empty
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the URL is a
     *     list or group
     */
    public Optional<String> url() {
        Optional<String> url = option("url", String.class);
        if (url.isPresent() && url.get().isEmpty()) {
            throw refused("url", "must not be empty");
        }
        return url;
    }

    /**
     * Returns the host name.
     *
     * @return the host, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the host is a
     *     list or group
     */
    public Optional<String> host() {
        return option("host", String.class);
    }

    /**
     * Returns the port.
     *
     * @return the port between 1 and 65535, empty when none was set
     * @throws DatabaseConfigException if the port is out of range
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the port is
     *     not a whole number
     */
    public OptionalInt port() {
        Optional<Integer> port = option("port", int.class);
        if (!port.isPresent()) {
            return OptionalInt.empty();
        }
        if (port.get() < 1 || port.get() > MAX_PORT) {
            throw refused("port", "must be between 1 and " + MAX_PORT);
        }
        return OptionalInt.of(port.get());
    }

    /**
     * Returns the database name or file path.
     *
     * @return the database, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the database
     *     is a list or group
     */
    public Optional<String> database() {
        return option("database", String.class);
    }

    /**
     * Returns the user name.
     *
     * @return the user name, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the user name
     *     is a list or group
     */
    public Optional<String> username() {
        return option("username", String.class);
    }

    /**
     * Returns the password.
     *
     * @return the password in clear text, empty when none was set; never log it
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the password
     *     is a list or group
     */
    public Optional<String> password() {
        return option("password", String.class);
    }

    /**
     * Returns the table prefix.
     *
     * @return the prefix, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the prefix is
     *     a list or group
     */
    public Optional<String> prefix() {
        return option("prefix", String.class);
    }

    /**
     * Returns whether the connection runs in strict transaction mode.
     *
     * @return the flag, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the value is
     *     not {@code true} or {@code false}
     */
    public Optional<Boolean> strictTransactions() {
        return option("strict_transactions", boolean.class);
    }

    /**
     * Returns whether a root transaction binds the thread that opened it.
     *
     * @return the flag, empty when none was set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the value is
     *     not {@code true} or {@code false}
     */
    public Optional<Boolean> threadBoundTransactions() {
        return option("thread_bound_transactions", boolean.class);
    }

    /**
     * Returns the time zone named by the {@code timezone} option.
     *
     * <p>The value is used as it is stored, with no trimming, and is read as a region id, a short
     * id, or a fixed offset. The short ids {@code EST}, {@code MST} and {@code HST} are the fixed
     * offsets -05:00, -07:00 and -10:00 on every Java version. An empty or blank text is a value
     * and fails the check like any other text that names no zone. An offset with seconds is refused.
     *
     * @return the zone, empty when the option is missing, stored as null or an empty list or group
     * @throws DatabaseConfigException if the value holds other characters, names no zone, or is an
     *     offset with seconds
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the stored
     *     value is a list or group that is not empty, or the source cannot return it as text
     */
    public Optional<ZoneId> timeZone() {
        return option("timezone", String.class).map(this::zoneOf);
    }

    // JDK 25 maps these three ids to regions, earlier versions to offsets, so they are pinned here.
    private static Map<String, String> shortZoneIds() {
        Map<String, String> ids = new HashMap<>(ZoneId.SHORT_IDS);
        ids.put("EST", "-05:00");
        ids.put("MST", "-07:00");
        ids.put("HST", "-10:00");
        return Collections.unmodifiableMap(ids);
    }

    private ZoneId zoneOf(String id) {
        if (!TIME_ZONE_VALUE.matcher(id).matches()) {
            throw refused("timezone", "may hold only letters, digits and / _ + - :");
        }
        ZoneId zone;
        try {
            zone = ZoneId.of(id, SHORT_ZONE_IDS);
        } catch (DateTimeException unknownZone) {
            // The JDK message quotes the value, so it is not kept as the cause.
            throw refused("timezone", TIME_ZONE_NAME_REASON);
        }
        if (zone.normalized() instanceof ZoneOffset
                && ((ZoneOffset) zone.normalized()).getTotalSeconds() % SECONDS_PER_MINUTE != 0) {
            throw refused("timezone", TIME_ZONE_NAME_REASON);
        }
        return zone;
    }

    /**
     * Returns how long the driver waits for a lock, from the {@code lock_wait} option.
     *
     * <p>The value is a whole number of milliseconds from 1 to 2147483647.
     *
     * @return the wait in milliseconds, empty when the option is missing, stored as null or an
     *     empty list or group
     * @throws DatabaseConfigException if the number is zero, negative or above 2147483647; the
     *     message names the full key, never the value
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the stored
     *     value is not a whole number, or is a list or group that is not empty
     */
    public OptionalLong lockWaitMillis() {
        Optional<Long> millis = option("lock_wait", long.class);
        if (!millis.isPresent()) {
            return OptionalLong.empty();
        }
        if (millis.get() < 1 || millis.get() > Integer.MAX_VALUE) {
            throw refused("lock_wait",
                    "must be between 1 and " + Integer.MAX_VALUE + " milliseconds");
        }
        return OptionalLong.of(millis.get());
    }

    /**
     * Returns the config of the read side: this connection with the values of its {@code read}
     * group laid over it.
     *
     * <p>The read group allows only {@code host}, {@code port}, {@code database},
     * {@code username}, {@code password} and {@code url}; their values are checked when they are
     * read. The returned config has no read side of its own, and every other setting is the one of
     * this connection.
     *
     * @return the config for the read connection, empty when the read group sets nothing
     * @throws DatabaseConfigException if {@code read} is a value and not a group, or holds a key
     *     that is not a read-side key and is not null
     */
    public Optional<ConnectionConfig> readConfig() {
        if (isReadView) {
            return Optional.empty();
        }
        if (source.get(writeKey(READ_KEY)).isPresent()) {
            throw refused(READ_KEY, "is a group, not a value");
        }
        boolean hasReadSide = false;
        for (String option : source.keys(writeKey(READ_KEY))) {
            if (!isSetInRead(option)) {
                continue;
            }
            if (!READ_SIDE_KEYS.contains(option)) {
                throw ConnectionErrors.invalidConfig(
                        name, readKey(option), "is not a read-side key");
            }
            hasReadSide = true;
        }
        return hasReadSide
                ? Optional.of(new ConnectionConfig(name, source, true))
                : Optional.empty();
    }

    /**
     * Describes the config with every secret masked, without checking or converting a value.
     *
     * @return the settings as stored and the names of the options that are set, never a password
     *     or an option value
     */
    @Override
    public String toString() {
        StringBuilder out = new StringBuilder("ConnectionConfig{name=").append(name);
        for (String option : CORE_KEYS) {
            Optional<String> text = "url".equals(option) && isUrlReplaced()
                    ? Optional.empty()
                    : source.get(key(option));
            text.ifPresent(value -> out.append(", ").append(option).append('=')
                    .append(shown(option, value)));
        }
        Set<String> options = new TreeSet<>(source.keys(DatabaseConfig.CONNECTIONS + "." + name));
        options.removeAll(CORE_KEYS);
        options.remove(READ_KEY);
        options.removeIf(option -> !isSet(source, writeKey(option)));
        return out.append(", options=").append(options).append('}').toString();
    }

    private static String shown(String option, String value) {
        if ("password".equals(option)) {
            return MASK;
        }
        return "url".equals(option) ? mask(value) : value;
    }
}
