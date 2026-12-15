package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.service.QuestionFileParser.ParseResult;
import io.github.fedetammaro.fyf.service.QuestionFileParser.ParsedQuestion;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QuestionFileParserTest {

    private static ParseResult parse(String content) {
        return QuestionFileParser.parse(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesValidLinesWithLineNumbers() {
        ParseResult result = parse("a @@ b\n\n# c\nd @@ e");

        assertThat(result.questions()).containsExactly(
                new ParsedQuestion(1, "a", "b"),
                new ParsedQuestion(4, "d", "e"));
        assertThat(result.invalidLines()).isEmpty();
    }

    @Test
    void reportsInvalidLines() {
        ParseResult result = parse("no separator\n @@ x\ny @@ \nz @@ w @@ v\nok @@ fine");

        assertThat(result.questions()).containsExactly(new ParsedQuestion(5, "ok", "fine"));
        assertThat(result.invalidLines()).containsExactly(1, 2, 3, 4);
    }

    @Test
    void enforcesLengthLimits() {
        String q500 = "q".repeat(500);
        String a200 = "a".repeat(200);
        ParseResult result = parse(
                q500 + "q @@ ok\n"
                + "ok @@ " + a200 + "a\n"
                + q500 + " @@ " + a200);

        assertThat(result.invalidLines()).containsExactly(1, 2);
        assertThat(result.questions()).containsExactly(new ParsedQuestion(3, q500, a200));
    }

    @Test
    void handlesBomAndCrlf() {
        ParseResult result = parse("﻿a @@ b\r\nc @@ d\r\n");

        assertThat(result.questions()).containsExactly(
                new ParsedQuestion(1, "a", "b"),
                new ParsedQuestion(2, "c", "d"));
    }

    @Test
    void rejectsNonUtf8() {
        byte[] latin1 = "perché @@ sì".getBytes(StandardCharsets.ISO_8859_1);

        assertThatThrownBy(() -> QuestionFileParser.parse(latin1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Il file deve essere in UTF-8");
    }

    @Test
    void parsesTheBundledSeedFiles() throws Exception {
        for (Language language : Language.values()) {
            byte[] seed = new ClassPathResource("questions-seed-" + language + ".txt").getInputStream().readAllBytes();

            ParseResult result = QuestionFileParser.parse(seed);

            assertThat(result.questions()).hasSize(25); // the "# Format: question @@ ..." line is a comment, not a question
            assertThat(result.questions()).extracting(q -> q.text().toLowerCase()).doesNotHaveDuplicates();
            assertThat(result.invalidLines()).isEmpty();
        }
    }
}
