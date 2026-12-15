package io.github.fedetammaro.fyf.model;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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

    // The default lets "ddl-auto: update" add the column to a table that already has
    // questions: the ones from before this column existed are all Italian.
    @Convert(converter = LanguageConverter.class)
    @Column(name = "language", columnDefinition = "VARCHAR(2) DEFAULT 'it' NOT NULL", nullable = false)
    private Language language;

    protected Question() {
        // required by JPA
    }

    public Question(String text, String correctAnswer, Language language) {
        this.text = text;
        this.correctAnswer = correctAnswer;
        this.language = language;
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

    public Language getLanguage() {
        return language;
    }

    /**
     * Plain text in the database. With {@code @Enumerated} Hibernate adds a
     * check constraint listing today's languages, and "ddl-auto: update" never
     * changes it: a language added later would be refused.
     */
    static class LanguageConverter implements AttributeConverter<Language, String> {

        @Override
        public String convertToDatabaseColumn(Language language) {
            return language == null ? null : language.name();
        }

        @Override
        public Language convertToEntityAttribute(String value) {
            return value == null ? null : Language.valueOf(value);
        }
    }
}
