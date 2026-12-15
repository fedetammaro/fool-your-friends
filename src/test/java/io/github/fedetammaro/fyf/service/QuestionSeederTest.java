package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/** Each language with no questions gets its own sample file, whatever the other ones contain. */
@SpringBootTest
@Transactional
class QuestionSeederTest {

    @Autowired
    private QuestionSeeder seeder;
    @Autowired
    private QuestionRepository questionRepository;

    @BeforeEach
    void emptyBank() {
        questionRepository.deleteAll();
    }

    @Test
    void anEmptyBankGetsEveryLanguage() throws Exception {
        seeder.run();

        assertThat(questionRepository.findByLanguage(Language.it)).hasSize(25);
        assertThat(questionRepository.findByLanguage(Language.en)).hasSize(25);
    }

    @Test
    void aBankWithOnlyItalianQuestionsKeepsThemAndGetsTheEnglishOnes() throws Exception {
        questionRepository.save(new Question("Mia domanda?", "sì", Language.it));

        seeder.run();

        assertThat(questionRepository.findByLanguage(Language.it))
                .extracting(Question::getText).containsExactly("Mia domanda?");
        assertThat(questionRepository.findByLanguage(Language.en)).hasSize(25);
    }

    @Test
    void aBankWithEveryLanguageIsLeftAlone() throws Exception {
        questionRepository.save(new Question("Mia domanda?", "sì", Language.it));
        questionRepository.save(new Question("My question?", "yes", Language.en));

        seeder.run();

        assertThat(questionRepository.count()).isEqualTo(2);
    }
}
