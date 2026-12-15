package io.github.fedetammaro.fyf.service;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads a question file in the {@code question @@ correct answer} format, one
 * per line: the same "@@" format as the original bot's import script. Used both
 * for the sample bank loaded at first startup and for files uploaded from the
 * admin page.
 * <p>
 * Unlike the original, which silently skipped malformed lines, invalid lines are
 * returned here with their number, so whoever uploads a file knows what to fix.
 * Empty lines and lines starting with {@code #} are ignored.
 */
public final class QuestionFileParser {

    public static final int MAX_QUESTION_LENGTH = 500;
    public static final int MAX_ANSWER_LENGTH = 200;

    private static final String SEPARATOR = "@@";

    public record ParsedQuestion(int lineNumber, String text, String correctAnswer) {
    }

    public record ParseResult(List<ParsedQuestion> questions, List<Integer> invalidLines) {
    }

    private QuestionFileParser() {
    }

    /**
     * @throws IllegalArgumentException if the content is not valid UTF-8: better
     *         to refuse the file than to import questions with broken accented
     *         letters
     */
    public static ParseResult parse(byte[] content) {
        String text = decodeUtf8(content);
        if (text.startsWith("﻿")) {
            text = text.substring(1); // BOM added by some Windows editors
        }

        List<ParsedQuestion> questions = new ArrayList<>();
        List<Integer> invalidLines = new ArrayList<>();
        String[] lines = text.split("\r?\n", -1);
        for (int i = 0; i < lines.length; i++) {
            int lineNumber = i + 1;
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            ParsedQuestion question = parseLine(lineNumber, line);
            if (question == null) {
                invalidLines.add(lineNumber);
            } else {
                questions.add(question);
            }
        }
        return new ParseResult(questions, invalidLines);
    }

    /** @return the question, or {@code null} if the line is not valid */
    private static ParsedQuestion parseLine(int lineNumber, String line) {
        int separator = line.indexOf(SEPARATOR);
        // More than one "@@" is ambiguous: there is no telling where the question ends.
        if (separator < 0 || line.indexOf(SEPARATOR, separator + SEPARATOR.length()) >= 0) {
            return null;
        }
        String question = line.substring(0, separator).trim();
        String answer = line.substring(separator + SEPARATOR.length()).trim();
        if (question.isEmpty() || answer.isEmpty()
                || question.length() > MAX_QUESTION_LENGTH || answer.length() > MAX_ANSWER_LENGTH) {
            return null;
        }
        return new ParsedQuestion(lineNumber, question, answer);
    }

    private static String decodeUtf8(byte[] content) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Il file deve essere in UTF-8", e);
        }
    }
}
