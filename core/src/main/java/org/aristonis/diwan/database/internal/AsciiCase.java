// --- about start ---
// desc: Folds the letters A to Z to lower case and nothing else, so names match in every locale.
// outline: AsciiCase, lower, equalsIgnoreCase
// --- about end ---
package org.aristonis.diwan.database.internal;

import org.aristonis.diwan.database.Internal;

/**
 * Compares and folds names by the ASCII letters A to Z only.
 *
 * <p>The default locale and the full Unicode case rules are left out on purpose: a Turkish locale
 * would fold {@code I} to a dotless letter, and the Kelvin sign would fold into a plain {@code k}, so
 * two names would match under one setting and not under another.
 */
@Internal
public final class AsciiCase {

    private static final int CASE_OFFSET = 'a' - 'A';

    private AsciiCase() {
    }

    /**
     * Folds the letters A to Z to lower case and changes nothing else.
     *
     * @param text the text, never {@code null}
     * @return the folded text
     */
    public static String lower(String text) {
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] >= 'A' && chars[i] <= 'Z') {
                chars[i] = (char) (chars[i] + CASE_OFFSET);
            }
        }
        return new String(chars);
    }

    /**
     * Tells whether two texts are the same once the letters A to Z are folded to lower case.
     *
     * @param a the first text, never {@code null}
     * @param b the second text, never {@code null}
     * @return {@code true} when the folded texts are equal
     */
    public static boolean equalsIgnoreCase(String a, String b) {
        return lower(a).equals(lower(b));
    }
}
