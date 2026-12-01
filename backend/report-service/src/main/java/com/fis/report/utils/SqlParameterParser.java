package com.fis.report.utils;

import java.util.ArrayList;
import java.util.List;

public final class SqlParameterParser {

    private SqlParameterParser() {
    }

    public static ParsedSql parse(String sql) {
        String value = sql == null ? "" : sql;
        StringBuilder rewritten = new StringBuilder(value.length());
        List<String> parameters = new ArrayList<>();

        for (int position = 0; position < value.length();) {
            char current = value.charAt(position);
            if (current == '\'' || current == '"') {
                int end = skipQuoted(value, position, current);
                rewritten.append(value, position, end);
                position = end;
            } else if (current == '-' && hasNext(value, position, '-')) {
                int end = skipLineComment(value, position);
                rewritten.append(value, position, end);
                position = end;
            } else if (current == '/' && hasNext(value, position, '*')) {
                int end = skipBlockComment(value, position);
                rewritten.append(value, position, end);
                position = end;
            } else if ((current == 'q' || current == 'Q')
                    && position + 1 < value.length()
                    && value.charAt(position + 1) == '\'') {
                int end = skipAlternativeQuoted(value, position);
                rewritten.append(value, position, end);
                position = end;
            } else if (current == ':' && isBindPlaceholderStart(value, position)) {
                int end = position + 1;
                while (end < value.length() && isParameterCharacter(value.charAt(end))) {
                    end++;
                }
                parameters.add(value.substring(position + 1, end));
                rewritten.append('?');
                position = end;
            } else {
                rewritten.append(current);
                position++;
            }
        }

        return new ParsedSql(rewritten.toString(), parameters);
    }

    private static int skipQuoted(String value, int start, char quote) {
        int position = start + 1;
        while (position < value.length()) {
            if (value.charAt(position) == quote) {
                if (position + 1 < value.length() && value.charAt(position + 1) == quote) {
                    position += 2;
                } else {
                    return position + 1;
                }
            } else {
                position++;
            }
        }
        return value.length();
    }

    private static int skipAlternativeQuoted(String value, int start) {
        if (start + 2 >= value.length()) {
            return value.length();
        }
        char delimiter = value.charAt(start + 2);
        char closingDelimiter = switch (delimiter) {
            case '[' -> ']';
            case '(' -> ')';
            case '{' -> '}';
            case '<' -> '>';
            default -> delimiter;
        };
        for (int position = start + 3; position + 1 < value.length(); position++) {
            if (value.charAt(position) == closingDelimiter && value.charAt(position + 1) == '\'') {
                return position + 2;
            }
        }
        return value.length();
    }

    private static int skipLineComment(String value, int start) {
        int position = start + 2;
        while (position < value.length()
                && value.charAt(position) != '\n'
                && value.charAt(position) != '\r') {
            position++;
        }
        return position;
    }

    private static int skipBlockComment(String value, int start) {
        int end = value.indexOf("*/", start + 2);
        return end < 0 ? value.length() : end + 2;
    }

    private static boolean isBindPlaceholderStart(String value, int position) {
        if (position + 1 >= value.length()
                || !isParameterCharacter(value.charAt(position + 1))) {
            return false;
        }
        return (position == 0 || value.charAt(position - 1) != ':')
                && value.charAt(position + 1) != ':';
    }

    private static boolean isParameterCharacter(char value) {
        return (value >= 'A' && value <= 'Z')
                || (value >= 'a' && value <= 'z')
                || (value >= '0' && value <= '9')
                || value == '_';
    }

    private static boolean hasNext(String value, int position, char expected) {
        return position + 1 < value.length() && value.charAt(position + 1) == expected;
    }

    public record ParsedSql(String sql, List<String> parameters) {
        public ParsedSql {
            parameters = List.copyOf(parameters);
        }
    }
}
