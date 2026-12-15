package io.github.fedetammaro.fyf.repository;

import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Question;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByLanguage(Language language);

    boolean existsByLanguage(Language language);

    Page<Question> findByTextContainingIgnoreCaseAndLanguageIn(
            String text, Collection<Language> languages, Pageable pageable);

    /**
     * Removes the question from the "already seen" ones of every account:
     * without this step the database refuses to delete it (join table
     * constraint).
     */
    @Modifying
    @Query(value = "DELETE FROM account_seen_questions WHERE question_id = :id", nativeQuery = true)
    void unlinkFromAccounts(@Param("id") long id);
}
