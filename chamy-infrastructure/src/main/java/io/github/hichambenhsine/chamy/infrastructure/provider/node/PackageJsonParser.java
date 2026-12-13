package io.github.hichambenhsine.chamy.infrastructure.provider.node;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

final class PackageJsonParser {

    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private static final int MAX_NESTING_DEPTH = 64;

    record PackageJsonMetadata(
            String packageName,
            String packageManagerField,
            Map<String, String> scripts
    ) {
    }

    private PackageJsonParser() {
    }

    static Optional<PackageJsonMetadata> parse(Path packageJsonFile) {
        if (packageJsonFile == null || !Files.isRegularFile(packageJsonFile)) {
            return Optional.empty();
        }
        try {
            if (Files.size(packageJsonFile) > MAX_FILE_SIZE_BYTES) {
                return Optional.empty();
            }
            String raw = Files.readString(packageJsonFile, StandardCharsets.UTF_8);
            return parseContent(raw);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    static Optional<PackageJsonMetadata> parseContent(String content) {
        if (content == null || content.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonCursor cursor = new JsonCursor(content);
            return Optional.of(cursor.parseRootObject());
        } catch (JsonSyntaxException e) {
            return Optional.empty();
        }
    }

    private static final class JsonSyntaxException extends RuntimeException {
        JsonSyntaxException(String message) {
            super(message);
        }
    }

    private static final class JsonCursor {
        private final String input;
        private final int length;
        private int pos;

        JsonCursor(String input) {
            this.input = input;
            this.length = input.length();
            if (this.length > 0 && input.charAt(0) == '\uFEFF') {
                this.pos = 1;
            }
        }

        PackageJsonMetadata parseRootObject() {
            skipWhitespace();
            expect('{');

            String packageName = "";
            String packageManagerField = "";
            Map<String, String> scripts = Collections.emptyMap();

            skipWhitespace();
            if (peek() == '}') {
                pos++;
                skipTrailingWhitespaceAndEnsureEof();
                return new PackageJsonMetadata(packageName, packageManagerField, scripts);
            }

            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();

                switch (key) {
                    case "name" -> {
                        if (peek() == '"') {
                            packageName = readString();
                        } else {
                            skipValue(1);
                        }
                    }
                    case "packageManager" -> {
                        if (peek() == '"') {
                            packageManagerField = readString();
                        } else {
                            skipValue(1);
                        }
                    }
                    case "scripts" -> {
                        if (peek() == '{') {
                            scripts = readScriptsObject(1);
                        } else {
                            skipValue(1);
                        }
                    }
                    default -> skipValue(1);
                }

                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    break;
                } else {
                    throw new JsonSyntaxException("Expected ',' or '}' in root object.");
                }
            }

            skipTrailingWhitespaceAndEnsureEof();
            return new PackageJsonMetadata(packageName, packageManagerField, scripts);
        }

        private Map<String, String> readScriptsObject(int depth) {
            expect('{');
            Map<String, String> scripts = new LinkedHashMap<>();

            skipWhitespace();
            if (peek() == '}') {
                pos++;
                return Collections.unmodifiableMap(scripts);
            }

            while (true) {
                skipWhitespace();
                String scriptName = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();

                if (peek() == '"') {
                    String scriptCmd = readString();
                    if (!scriptName.isBlank()) {
                        scripts.put(scriptName, scriptCmd);
                    }
                } else {
                    skipValue(depth + 1);
                }

                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    break;
                } else {
                    throw new JsonSyntaxException("Expected ',' or '}' in scripts object.");
                }
            }
            return Collections.unmodifiableMap(scripts);
        }

        private void skipValue(int depth) {
            if (depth > MAX_NESTING_DEPTH) {
                throw new JsonSyntaxException("Maximum JSON nesting depth exceeded.");
            }
            skipWhitespace();
            char c = peek();
            switch (c) {
                case '"' -> readString();
                case '{' -> skipObject(depth + 1);
                case '[' -> skipArray(depth + 1);
                case 't' -> expectLiteral("true");
                case 'f' -> expectLiteral("false");
                case 'n' -> expectLiteral("null");
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        skipNumber();
                    } else {
                        throw new JsonSyntaxException("Unexpected token at index " + pos);
                    }
                }
            }
        }

        private void skipObject(int depth) {
            expect('{');
            skipWhitespace();
            if (peek() == '}') {
                pos++;
                return;
            }
            while (true) {
                skipWhitespace();
                readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                skipValue(depth);
                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == '}') {
                    pos++;
                    return;
                } else {
                    throw new JsonSyntaxException("Expected ',' or '}' in object.");
                }
            }
        }

        private void skipArray(int depth) {
            expect('[');
            skipWhitespace();
            if (peek() == ']') {
                pos++;
                return;
            }
            while (true) {
                skipWhitespace();
                skipValue(depth);
                skipWhitespace();
                char next = peek();
                if (next == ',') {
                    pos++;
                } else if (next == ']') {
                    pos++;
                    return;
                } else {
                    throw new JsonSyntaxException("Expected ',' or ']' in array.");
                }
            }
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < length) {
                char c = input.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= length) {
                        throw new JsonSyntaxException("Unterminated escape sequence.");
                    }
                    char escaped = input.charAt(pos++);
                    switch (escaped) {
                        case '"', '\\', '/' -> sb.append(escaped);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> sb.append(readUnicodeEscape());
                        default -> throw new JsonSyntaxException("Invalid escape character: \\" + escaped);
                    }
                } else if (c < 0x20) {
                    throw new JsonSyntaxException("Unescaped control character in JSON string.");
                } else {
                    sb.append(c);
                }
            }
            throw new JsonSyntaxException("Unterminated JSON string.");
        }

        private char readUnicodeEscape() {
            if (pos + 4 > length) {
                throw new JsonSyntaxException("Incomplete unicode escape.");
            }
            int codeUnit = 0;
            for (int i = 0; i < 4; i++) {
                char hex = input.charAt(pos++);
                int digit = Character.digit(hex, 16);
                if (digit < 0) {
                    throw new JsonSyntaxException("Invalid hex digit in unicode escape.");
                }
                codeUnit = (codeUnit << 4) | digit;
            }
            return (char) codeUnit;
        }

        private void skipNumber() {
            if (peek() == '-') {
                pos++;
            }
            if (pos >= length) {
                throw new JsonSyntaxException("Invalid JSON number.");
            }
            if (input.charAt(pos) == '0') {
                pos++;
            } else if (input.charAt(pos) >= '1' && input.charAt(pos) <= '9') {
                while (pos < length && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') {
                    pos++;
                }
            } else {
                throw new JsonSyntaxException("Invalid JSON number.");
            }

            if (pos < length && input.charAt(pos) == '.') {
                pos++;
                if (pos >= length || input.charAt(pos) < '0' || input.charAt(pos) > '9') {
                    throw new JsonSyntaxException("Invalid fraction in JSON number.");
                }
                while (pos < length && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') {
                    pos++;
                }
            }

            if (pos < length && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                pos++;
                if (pos < length && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) {
                    pos++;
                }
                if (pos >= length || input.charAt(pos) < '0' || input.charAt(pos) > '9') {
                    throw new JsonSyntaxException("Invalid exponent in JSON number.");
                }
                while (pos < length && input.charAt(pos) >= '0' && input.charAt(pos) <= '9') {
                    pos++;
                }
            }
        }

        private void expectLiteral(String literal) {
            if (pos + literal.length() > length || !input.regionMatches(pos, literal, 0, literal.length())) {
                throw new JsonSyntaxException("Expected literal " + literal);
            }
            pos += literal.length();
        }

        private void expect(char expected) {
            if (pos >= length || input.charAt(pos) != expected) {
                throw new JsonSyntaxException("Expected '" + expected + "' at index " + pos);
            }
            pos++;
        }

        private char peek() {
            if (pos >= length) {
                throw new JsonSyntaxException("Unexpected end of JSON input.");
            }
            return input.charAt(pos);
        }

        private void skipWhitespace() {
            while (pos < length) {
                char c = input.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private void skipTrailingWhitespaceAndEnsureEof() {
            skipWhitespace();
            if (pos != length) {
                throw new JsonSyntaxException("Unexpected trailing content after root JSON object.");
            }
        }
    }
}