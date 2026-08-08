package com.ffms.resqeats.common.logging;

import org.springframework.boot.ansi.AnsiColor;
import org.springframework.boot.ansi.AnsiOutput;
import org.springframework.boot.ansi.AnsiStyle;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a raw request body into something readable in a terminal: pretty
 * printed, secrets removed, field names highlighted.
 *
 * <p>Redaction is not optional. {@code /auth/login} and {@code /auth/register}
 * carry plaintext passwords and the refresh endpoints carry tokens; those must
 * never reach a log file, so the values are replaced before formatting rather
 * than filtered afterwards.</p>
 *
 * <p>Colour is emitted through {@link AnsiOutput}, so it disappears
 * automatically when output is not a terminal (see
 * {@code spring.output.ansi.enabled}).</p>
 */
public final class PayloadFormatter {

    /** Field names whose values are replaced wherever they appear, at any depth. */
    private static final Set<String> REDACTED_FIELDS = Set.of(
            "password", "currentpassword", "newpassword", "confirmpassword", "passwordhash",
            "token", "accesstoken", "refreshtoken", "idtoken", "jwt",
            "secret", "clientsecret", "authorization", "apikey",
            "cardnumber", "cvv", "pin", "otp");

    private static final String REDACTED = "«redacted»";

    /** Matches a pretty printed JSON field name, for highlighting only. */
    private static final Pattern FIELD_NAME = Pattern.compile("\"([^\"\\n]+)\"\\s*:");

    /** Jackson 3 mappers are immutable, so this is built once and shared. */
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private PayloadFormatter() {
    }

    /**
     * Format a body for logging.
     *
     * @param body        raw bytes; may be empty
     * @param contentType request content type, may be null
     * @param maxBytes    bodies larger than this are truncated
     * @return a display string, or null when there is nothing worth printing
     */
    public static String format(byte[] body, String contentType, int maxBytes) {
        if (body == null || body.length == 0) {
            return null;
        }

        boolean truncated = body.length > maxBytes;
        String raw = new String(truncated ? java.util.Arrays.copyOf(body, maxBytes) : body,
                StandardCharsets.UTF_8);

        String rendered = isJson(contentType) ? formatJson(raw) : null;
        if (rendered == null) {
            // Not JSON, or unparseable — show it verbatim so a malformed payload
            // is still visible, which is usually the reason it is being read.
            rendered = raw.strip();
            if (rendered.isEmpty()) {
                return null;
            }
        }

        if (truncated) {
            rendered += AnsiOutput.toString(AnsiStyle.FAINT,
                    "\n… truncated at " + maxBytes + " bytes (" + body.length + " total)", AnsiStyle.NORMAL);
        }
        return rendered;
    }

    /**
     * Redact sensitive values in a query string.
     *
     * <p>The realtime WebSocket endpoint takes its JWT as {@code ?token=…}
     * because browsers cannot set headers on a WebSocket handshake, so without
     * this a usable access token would be written to the log in full.</p>
     *
     * @param query raw query string, may be null
     * @return the query with sensitive values replaced, or null if none given
     */
    public static String redactQuery(String query) {
        if (query == null || query.isEmpty()) {
            return query;
        }
        StringBuilder out = new StringBuilder(query.length());
        for (String pair : query.split("&")) {
            if (out.length() > 0) {
                out.append('&');
            }
            int eq = pair.indexOf('=');
            if (eq < 0) {
                out.append(pair);
                continue;
            }
            String name = pair.substring(0, eq);
            out.append(name).append('=');
            out.append(isSensitive(name) ? REDACTED : pair.substring(eq + 1));
        }
        return out.toString();
    }

    private static boolean isSensitive(String name) {
        String key = name.toLowerCase().replace("_", "").replace("-", "");
        return REDACTED_FIELDS.contains(key);
    }

    private static boolean isJson(String contentType) {
        return contentType != null && contentType.toLowerCase().contains("json");
    }

    private static String formatJson(String raw) {
        try {
            JsonNode root = MAPPER.readTree(raw);
            redact(root);
            String pretty = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
            return highlight(pretty);
        } catch (Exception e) {
            return null; // caller falls back to the raw text
        }
    }

    /**
     * Replace sensitive values in place, walking the whole tree so nested
     * objects and arrays are covered too.
     */
    private static void redact(JsonNode node) {
        if (node instanceof ObjectNode object) {
            // Jackson 3 renamed fieldNames() to propertyNames(); copied because
            // the loop writes back into the node it is walking.
            for (String name : List.copyOf(object.propertyNames())) {
                if (REDACTED_FIELDS.contains(name.toLowerCase())) {
                    object.put(name, REDACTED);
                } else {
                    redact(object.get(name));
                }
            }
        } else if (node instanceof ArrayNode array) {
            array.forEach(PayloadFormatter::redact);
        }
    }

    /**
     * Colour field names, and the redaction marker so it is obvious a value was
     * withheld rather than actually being that string.
     *
     * <p>Display only: this matches on the pretty printed text rather than
     * re-tokenising, so a string value containing {@code ":} could be tinted
     * too. That is cosmetic and never changes the logged content.</p>
     */
    private static String highlight(String pretty) {
        Matcher matcher = FIELD_NAME.matcher(pretty);
        StringBuilder out = new StringBuilder(pretty.length() + 64);
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    AnsiOutput.toString(AnsiColor.BRIGHT_CYAN, "\"" + matcher.group(1) + "\"",
                            AnsiColor.DEFAULT, ":")));
        }
        matcher.appendTail(out);

        return out.toString().replace("\"" + REDACTED + "\"",
                AnsiOutput.toString(AnsiColor.BRIGHT_MAGENTA, "\"" + REDACTED + "\"", AnsiColor.DEFAULT));
    }
}
