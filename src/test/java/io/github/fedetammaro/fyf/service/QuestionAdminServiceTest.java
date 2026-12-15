package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.rest.AdminQuestionDto;
import io.github.fedetammaro.fyf.dto.rest.AdminQuestionPageDto;
import io.github.fedetammaro.fyf.dto.rest.UploadReportDto;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.AccountRepository;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class QuestionAdminServiceTest {

    @Autowired
    private QuestionAdminService service;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void emptyBank() {
        // The seeder loaded the sample bank at startup: every test starts empty (rolled back
        // at the end).
        questionRepository.deleteAll();
    }

    @Test
    void addsAQuestion() {
        AdminQuestionDto dto = service.add(" Qual è? ", " Lui ", Language.it);

        assertThat(dto.text()).isEqualTo("Qual è?");
        assertThat(dto.correctAnswer()).isEqualTo("Lui");
        assertThat(questionRepository.count()).isEqualTo(1);
    }

    @Test
    void refusesDuplicatesIgnoringCase() {
        service.add("Qual è?", "x", Language.it);

        assertThatThrownBy(() -> service.add("QUAL È? ", "y", Language.it))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Questa domanda esiste già");
        assertThat(questionRepository.count()).isEqualTo(1);
    }

    @Test
    void refusesEmptyAndTooLong() {
        String[][] invalid = {
                {"", "a"},
                {"q", "  "},
                {"q".repeat(501), "a"},
                {"q", "a".repeat(201)},
                {null, "a"},
        };
        for (String[] pair : invalid) {
            assertThatThrownBy(() -> service.add(pair[0], pair[1], Language.it))
                    .as("%s / %s", pair[0], pair[1])
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(questionRepository.count()).isZero();
    }

    @Test
    void importsAFileAndReports() {
        questionRepository.save(new Question("Vecchia", "a", Language.it));
        byte[] file = "Nuova @@ b\nvecchia @@ c\n# x\nrotta\nNuova @@ d".getBytes(StandardCharsets.UTF_8);

        UploadReportDto report = service.importFile(file, Language.it);

        assertThat(report.added()).isEqualTo(1);
        assertThat(report.duplicates()).isEqualTo(2);
        assertThat(report.invalidLines()).containsExactly(4);
        assertThat(questionRepository.count()).isEqualTo(2);
    }

    @Test
    void listsNewestFirstWithSearchAndPaging() {
        for (int i = 1; i <= 25; i++) {
            service.add("Domanda numero " + i + (i == 7 ? " sul Vulcano" : ""), "r" + i, Language.it);
        }

        AdminQuestionPageDto first = service.list("", null, 0);
        assertThat(first.items()).hasSize(20);
        assertThat(first.totalPages()).isEqualTo(2);
        assertThat(first.totalItems()).isEqualTo(25);
        assertThat(first.items().get(0).text()).isEqualTo("Domanda numero 25");
        assertThat(service.list(null, null, 1).items()).hasSize(5);

        AdminQuestionPageDto found = service.list("vulcano", null, 0);
        assertThat(found.items()).extracting(AdminQuestionDto::text).containsExactly("Domanda numero 7 sul Vulcano");
    }

    @Test
    void deletesAQuestionAlreadySeenByAnAccount() {
        Question question = questionRepository.save(new Question("Vista", "sì", Language.it));
        Account account = new Account("lettore", "hash");
        account.getSeenQuestions().add(question);
        accountRepository.save(account);
        entityManager.flush();
        entityManager.clear();

        service.delete(question.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(questionRepository.findById(question.getId())).isEmpty();
        assertThat(accountRepository.findById(account.getId()).orElseThrow().getSeenQuestions()).isEmpty();
    }

    @Test
    void deleteOfMissingQuestionIsNotFound() {
        assertThatThrownBy(() -> service.delete(999_999L))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessage("Domanda non trovata");
    }

    @Test
    void theSameTextIsADuplicateOnlyWithinItsLanguage() {
        service.add("Pizza?", "x", Language.it);
        service.add("pizza?", "y", Language.en);

        assertThatThrownBy(() -> service.add("PIZZA?", "z", Language.en)).isInstanceOf(IllegalArgumentException.class);
        assertThat(questionRepository.count()).isEqualTo(2);
    }

    @Test
    void anImportedFileTakesTheChosenLanguage() {
        service.add("Pizza?", "x", Language.it);

        UploadReportDto report = service.importFile(
                "Pizza? @@ a\npizza? @@ b".getBytes(StandardCharsets.UTF_8), Language.en);

        assertThat(report.added()).isEqualTo(1);
        assertThat(report.duplicates()).isEqualTo(1);
        assertThat(questionRepository.findByLanguage(Language.en)).hasSize(1);
    }

    @Test
    void listsByLanguageAloneAndWithTheSearch() {
        service.add("Vulcano uno", "x", Language.it);
        service.add("Fiume", "x", Language.it);
        service.add("Vulcano two", "x", Language.en);
        service.add("100% of ___", "x", Language.en);

        assertThat(service.list("", Language.it, 0).items()).extracting(AdminQuestionDto::language)
                .containsExactly(Language.it, Language.it);
        assertThat(service.list("vulcano", Language.en, 0).items()).extracting(AdminQuestionDto::text)
                .containsExactly("Vulcano two");
        assertThat(service.list("vulcano", null, 0).items()).hasSize(2);
        // "_" and "%" are plain characters here, not SQL wildcards.
        assertThat(service.list("___", null, 0).items()).hasSize(1);
        assertThat(service.list("%", null, 0).items()).hasSize(1);
    }

    @Test
    void addAndImportNeedALanguage() {
        assertThatThrownBy(() -> service.add("q", "a", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.importFile("q @@ a".getBytes(StandardCharsets.UTF_8), null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
