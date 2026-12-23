// --- about start ---
// desc: Describes the eloquent JSON package: the codec contract, the parser and the standard
//   codec.
// --- about end ---
/**
 * The JSON codec behind the model JSON casts and model serialization.
 *
 * <p>A {@link org.aristonis.diwan.database.eloquent.json.JsonCodec} pairs a
 * {@link org.aristonis.diwan.contracts.support.JsonEncoder} with decoding.
 * {@link org.aristonis.diwan.database.eloquent.json.JsonCodec#standard()} pairs a strict RFC 8259
 * parser with the built-in encoder of the collections library; non-ASCII text is written as it is.
 * Decoded numbers are {@code Long}, {@code BigInteger} or {@code BigDecimal} — never
 * {@code Double} — so a decode followed by an encode never rounds.
 *
 * <p>This package holds the codec contract, the parser and the standard implementation. It does
 * not hold casts, model code or any database type.
 */
package org.aristonis.diwan.database.eloquent.json;
