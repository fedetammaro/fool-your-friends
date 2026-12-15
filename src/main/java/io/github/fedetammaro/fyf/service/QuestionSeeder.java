package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Loads a sample question bank at first startup, if the database is empty. File
 * format: one question per line, {@code text @@ correct answer}, read by
 * {@link QuestionFileParser} — the same "@@" format used by the original bot's
 * import script.
 * <p>
 * The questions in {@code questions-seed.txt} were written from scratch for this
 * project.
 */
@Component
public class QuestionSeeder implements CommandLineRunner {

    private final QuestionRepository questionRepository;

    public QuestionSeeder(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Override
    public void run(String... args) throws Exception {
        if (questionRepository.count() > 0) {
            return;
        }

        byte[] content;
        try (InputStream in = new ClassPathResource("questions-seed.txt").getInputStream()) {
            content = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Impossibile caricare la banca domande di esempio", e);
        }

        List<Question> seed = QuestionFileParser.parse(content).questions().stream()
                .map(q -> new Question(q.text(), q.correctAnswer()))
                .toList();
        questionRepository.saveAll(seed);
    }
}
