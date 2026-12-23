package com.ircnet.service.clis;

/**
 * Channel identity follows ircd's common/match.c tables: only ASCII A-Z
 * are folded. Brackets, braces and other punctuation remain distinct.
 */
public final class ChannelName {
    private ChannelName() {
    }

    public static String key(String name) {
        StringBuilder result = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            result.append(c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c);
        }
        return result.toString();
    }
}
