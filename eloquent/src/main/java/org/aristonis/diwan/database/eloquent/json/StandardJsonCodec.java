// --- about start ---
// desc: Implements the built-in JSON codec by parsing with JsonParser and writing with the shared
//   strict encoder of diwan-collections.
// outline: encoder, decode
// --- about end ---
package org.aristonis.diwan.database.eloquent.json;

import org.aristonis.diwan.collection.json.StrictJsonEncoder;
import org.aristonis.diwan.contracts.support.JsonEncoder;

/**
 * The built-in codec: {@link JsonParser} for reading, {@link StrictJsonEncoder} for writing.
 * Stateless.
 */
final class StandardJsonCodec implements JsonCodec {

    static final StandardJsonCodec INSTANCE = new StandardJsonCodec();

    private static final JsonEncoder ENCODER = new StrictJsonEncoder();

    private StandardJsonCodec() {
    }

    @Override
    public JsonEncoder encoder() {
        return ENCODER;
    }

    @Override
    public Object decode(String text) {
        return JsonParser.parse(text);
    }
}
