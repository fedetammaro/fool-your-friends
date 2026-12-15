package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * At startup, loads the sample questions of each language that has none, so an
 * installation from before a language existed gets its samples too. File format:
 * one question per line, {@code text @@ correct answer}, read by
 * {@link QuestionFileParser} — the same "@@" format used by the original bot's
 * import script.
 * <p>
 * The questions in {@code questions-seed-*.txt} were written from scratch for
 * this project.
 */
@Component
public class QuestionSeeder implements CommandLineRunner {

    private final QuestionRepository questionRepository;

    public QuestionSeeder(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public void run(String... args) {
        for (Language language : Language.values()) {
            if (!questionRepository.existsByLanguage(language)) {
                load(language);
            }
        }
    }

    private void load(Language language) {
        byte[] content;
        try (InputStream in = new ClassPathResource("questions-seed-" + language + ".txt").getInputStream()) {
            content = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Impossibile caricare la banca domande di esempio", e);
        }

        List<Question> seed = QuestionFileParser.parse(content).questions().stream()
                .map(q -> new Question(q.text(), q.correctAnswer(), language))
                .toList();
        questionRepository.saveAll(seed);
    }
}
