// --- about start ---
// desc: Defines the codec of a model: the encoder it writes JSON with, and decoding to plain Java
//   values.
// outline: encoder, decode, standard
// --- about end ---
package org.aristonis.diwan.database.eloquent.json;

import org.aristonis.diwan.contracts.support.JsonEncoder;
import org.aristonis.diwan.database.eloquent.exception.JsonException;

/**
 * Pairs the {@link JsonEncoder} that writes JSON text with the decoding that reads it back.
 *
 * <p>Writing is the encoder's job alone: its value model, its text rules, its depth limit and its
 * errors, which are the contracts JSON exceptions. Decoding gives the value model
 * {@code Map<String, ?>} for objects, {@code List} for arrays, {@code String}, {@code Boolean},
 * {@code null} and numbers.
 *
 * <p>A model's codec writes its JSON casts and {@code toJson()}. A {@code ModelCollection} writes
 * its {@code toJson()} with the built-in writer; pass the codec's encoder to
 * {@code toJson(JsonEncoder)} to use it for the whole list.
 *
 * @implSpec Implementations must be safe to share across threads. The contracts testing artifact
 *     checks the encoder with {@code JsonEncoderContract}. {@link #decode(String)} must throw
 *     {@link JsonException} for every failure and must never put the input text or a value into an
 *     exception message.
 */
public interface JsonCodec {

    /**
     * Returns the encoder that writes the JSON casts and the JSON form of a model.
     *
     * @return the encoder, the same rules on every call, never {@code null}
     */
    JsonEncoder encoder();

    /**
     * Decodes JSON text into plain Java values.
     *
     * <p>Objects decode to a mutable {@code LinkedHashMap} in first-seen key order; for a
     * duplicate key the last value wins. Arrays decode to a mutable {@code List}.
     *
     * @param text the JSON text
     * @return the decoded value, null for JSON {@code null}
     * @throws JsonException when the text is null or is not valid JSON
     */
    Object decode(String text);

    /**
     * Returns the built-in strict codec.
     *
     * @return the shared standard codec, safe across threads
     */
    static JsonCodec standard() {
        return StandardJsonCodec.INSTANCE;
    }
}
