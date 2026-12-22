package com.capstone.fraudcase.knowledge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses a synthetic policy Markdown file: a {@code key: value} header block followed by {@code ## <section> <title>}
 * headings. Each section becomes one coherent chunk (long sections are split on paragraph boundaries) and keeps the
 * document metadata so citations can point to the exact source.
 */
public final class PolicyDocumentParser {

    static final int MAX_CHUNK_CHARS = 1400;
    private static final Pattern HEADER = Pattern.compile("^([A-Za-z]+):\\s*(.+)$");
    private static final Pattern SECTION = Pattern.compile("^##\\s+(\\d+(?:\\.\\d+)*)\\s+(.+)$");
    private static final List<String> REQUIRED = List.of("documentId", "version", "status", "owner", "effectiveDate",
            "chunkPrefix");

    private PolicyDocumentParser() {
    }

    public record ParsedChunk(String chunkId, String section, String sectionTitle, String text) {
    }

    public record ParsedDocument(String source, Map<String, String> header, String title, List<ParsedChunk> chunks) {
        public String documentId() {
            return header.get("documentId");
        }

        public String version() {
            return header.get("version");
        }
    }

    public static ParsedDocument parse(String source, String content) {
        Map<String, String> header = new LinkedHashMap<>();
        List<ParsedChunk> chunks = new ArrayList<>();
        String title = source;
        String[] lines = content.replace("\r\n", "\n").split("\n");
        int i = 0;
        for (; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.startsWith("## ")) {
                break;
            }
            if (line.startsWith("# ")) {
                title = line.substring(2).trim();
                continue;
            }
            Matcher m = HEADER.matcher(line);
            if (m.matches()) {
                header.put(m.group(1), m.group(2).trim());
            }
        }
        for (String key : REQUIRED) {
            if (!header.containsKey(key)) {
                throw new IllegalArgumentException(source + ": missing required header field '" + key + "'");
            }
        }
        if (!"TRAINING_ONLY".equals(header.get("status"))) {
            throw new IllegalArgumentException(source + ": only status TRAINING_ONLY documents are approved");
        }
        String prefix = header.get("chunkPrefix");
        String section = null;
        String sectionTitle = null;
        StringBuilder body = new StringBuilder();
        for (; i < lines.length; i++) {
            Matcher m = SECTION.matcher(lines[i].trim());
            if (m.matches()) {
                flush(prefix, section, sectionTitle, body, chunks);
                section = m.group(1);
                sectionTitle = m.group(2).trim();
                body.setLength(0);
            } else if (section != null) {
                body.append(lines[i]).append('\n');
            }
        }
        flush(prefix, section, sectionTitle, body, chunks);
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException(source + ": no '## <section> <title>' sections found");
        }
        return new ParsedDocument(source, Map.copyOf(header), title, List.copyOf(chunks));
    }

    private static void flush(String prefix, String section, String title, StringBuilder body,
                              List<ParsedChunk> chunks) {
        if (section == null || body.toString().isBlank()) {
            return;
        }
        String baseId = prefix + "-" + String.format("%3s", section.replace(".", "")).replace(' ', '0');
        List<String> parts = splitParagraphs(body.toString().trim());
        for (int p = 0; p < parts.size(); p++) {
            String id = parts.size() == 1 ? baseId : baseId + (char) ('a' + p);
            chunks.add(new ParsedChunk(id, section, title, parts.get(p)));
        }
    }

    private static List<String> splitParagraphs(String text) {
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String para : text.split("\n\\s*\n")) {
            if (current.length() > 0 && current.length() + para.length() > MAX_CHUNK_CHARS) {
                parts.add(current.toString().trim());
                current.setLength(0);
            }
            current.append(para.trim()).append("\n\n");
        }
        if (!current.toString().isBlank()) {
            parts.add(current.toString().trim());
        }
        return parts;
    }
}
