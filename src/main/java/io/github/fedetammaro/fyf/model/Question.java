package io.github.fedetammaro.fyf.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A question in the question bank. Compared with the original (which had a
 * separate {@code Answer} entity linked 1-to-1), the correct answer is a plain
 * text field here: the separate relation added no value (a question's correct
 * answer is never shared with others) and dropping it removes one more Hibernate
 * mapping.
 */
@Entity
@Table(name = "questions")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // No @Lob: with @Lob Hibernate treats the text as a CLOB and rejects the admin's
    // case-insensitive search. The column type stays TEXT.
    @Column(name = "text", columnDefinition = "TEXT", nullable = false)
    private String text;

    @Column(name = "correct_answer", columnDefinition = "TEXT", nullable = false)
    private String correctAnswer;

    protected Question() {
        // required by JPA
    }

    public Question(String text, String correctAnswer) {
        this.text = text;
        this.correctAnswer = correctAnswer;
    }

    public Long getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public String getCorrectAnswer() {
        return correctAnswer;
    }
}
