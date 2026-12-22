package com.sqdstudios.irene.util;

import java.util.Objects;
import java.util.regex.Pattern;

public final class RegexGenerator {

    private RegexGenerator() {
    }

    public static String create(String input) {
        Objects.requireNonNull(input, "input");

        StringBuilder regex = new StringBuilder(".*(?:");
        input.codePoints().forEach(codePoint -> {
            if (codePoint < 128 && Character.isLetter(codePoint)) {
                char lowerCase = Character.toLowerCase((char) codePoint);
                regex.append('[').append(characterVariants(lowerCase)).append("]+");
            } else {
                regex.append(Pattern.quote(new String(Character.toChars(codePoint)))).append('+');
            }
            regex.append("[\\W]*");
        });
        return regex.append(").*").toString();
    }

    private static String characterVariants(char character) {
        return switch (character) {
            case 'a' -> "aA@4";
            case 'b' -> "bB8";
            case 'e' -> "eE3";
            case 'g' -> "gG69";
            case 'i' -> "iI1!|";
            case 'l' -> "lL1|";
            case 'o' -> "oO0";
            case 's' -> "sS5";
            case 't' -> "tT7";
            case 'z' -> "zZ2";
            default -> "" + character + Character.toUpperCase(character);
        };
    }
}
