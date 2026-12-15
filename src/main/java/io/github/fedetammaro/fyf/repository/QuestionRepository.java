package io.github.fedetammaro.fyf.repository;

import io.github.fedetammaro.fyf.model.Question;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    Page<Question> findByTextContainingIgnoreCase(String text, Pageable pageable);

    /**
     * Removes the question from the "already seen" ones of every account:
     * without this step the database refuses to delete it (join table
     * constraint).
     */
    @Modifying
    @Query(value = "DELETE FROM account_seen_questions WHERE question_id = :id", nativeQuery = true)
    void unlinkFromAccounts(@Param("id") long id);
}
