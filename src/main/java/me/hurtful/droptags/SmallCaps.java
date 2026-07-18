package me.hurtful.droptags;

/**
 * Converts regular Latin text into Unicode small caps.
 * Letters are lowercased first and then mapped; anything without a small
 * caps equivalent (digits, punctuation, the letter x) passes through
 * unchanged.
 */
public final class SmallCaps {

    // a b c d e f g h i j k l m n o p q r s t u v w x y z
    // ᴀ ʙ ᴄ ᴅ ᴇ ꜰ ɢ ʜ ɪ ᴊ ᴋ ʟ ᴍ ɴ ᴏ ᴘ ǫ ʀ ꜱ ᴛ ᴜ ᴠ ᴡ x ʏ ᴢ
    private static final String ALPHABET =
            "ᴀʙᴄᴅᴇꜰɢʜɪᴊ"
                    + "ᴋʟᴍɴᴏᴘǫʀꜱᴛ"
                    + "ᴜᴠᴡxʏᴢ";

    private SmallCaps() {
    }

    public static String convert(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char lower = Character.toLowerCase(text.charAt(i));
            if (lower >= 'a' && lower <= 'z') {
                out.append(ALPHABET.charAt(lower - 'a'));
            } else {
                out.append(text.charAt(i));
            }
        }
        return out.toString();
    }
}
