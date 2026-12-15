package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.rest.AdminQuestionDto;
import io.github.fedetammaro.fyf.dto.rest.AdminQuestionPageDto;
import io.github.fedetammaro.fyf.dto.rest.UploadReportDto;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import io.github.fedetammaro.fyf.service.QuestionFileParser.ParseResult;
import io.github.fedetammaro.fyf.service.QuestionFileParser.ParsedQuestion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Management of the question bank from the admin page: adding one at a time,
 * loading from a file, list with search, deletion. In the original bot questions
 * were only loaded with the import script, with no interface. It never touches
 * games in progress: a question deleted mid-game stays in memory for that game
 * and only disappears from future ones.
 */
@Service
public class QuestionAdminService {

    static final int PAGE_SIZE = 20;

    private final QuestionRepository questionRepository;

    public QuestionAdminService(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    @Transactional
    public AdminQuestionDto add(String text, String correctAnswer, Language language) {
        requireLanguage(language);
        String question = text == null ? "" : text.trim();
        String answer = correctAnswer == null ? "" : correctAnswer.trim();
        if (question.isEmpty() || answer.isEmpty()) {
            throw new IllegalArgumentException("Domanda e risposta non possono essere vuote");
        }
        if (question.length() > QuestionFileParser.MAX_QUESTION_LENGTH) {
            throw new IllegalArgumentException(
                    "La domanda può avere al massimo " + QuestionFileParser.MAX_QUESTION_LENGTH + " caratteri");
        }
        if (answer.length() > QuestionFileParser.MAX_ANSWER_LENGTH) {
            throw new IllegalArgumentException(
                    "La risposta può avere al massimo " + QuestionFileParser.MAX_ANSWER_LENGTH + " caratteri");
        }
        if (existingTexts(language).contains(normalize(question))) {
            throw new IllegalArgumentException("Questa domanda esiste già");
        }
        return toDto(questionRepository.save(new Question(question, answer, language)));
    }

    @Transactional
    public UploadReportDto importFile(byte[] content, Language language) {
        requireLanguage(language);
        ParseResult parsed = QuestionFileParser.parse(content);
        Set<String> known = existingTexts(language);
        int added = 0;
        int duplicates = 0;
        for (ParsedQuestion q : parsed.questions()) {
            // add() also returns false for repetitions within the same file.
            if (known.add(normalize(q.text()))) {
                questionRepository.save(new Question(q.text(), q.correctAnswer(), language));
                added++;
            } else {
                duplicates++;
            }
        }
        return new UploadReportDto(added, duplicates, parsed.invalidLines());
    }

    /** @param language {@code null} for every language */
    @Transactional(readOnly = true)
    public AdminQuestionPageDto list(String query, Language language, int page) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        List<Language> languages = language == null ? List.of(Language.values()) : List.of(language);
        Page<Question> result = questionRepository.findByTextContainingIgnoreCaseAndLanguageIn(
                query == null ? "" : query.trim(), languages, pageable);
        return new AdminQuestionPageDto(
                result.map(QuestionAdminService::toDto).getContent(),
                result.getNumber(), result.getTotalPages(), result.getTotalElements());
    }

    @Transactional
    public void delete(long id) {
        if (!questionRepository.existsById(id)) {
            throw new NoSuchElementException("Domanda non trovata");
        }
        questionRepository.unlinkFromAccounts(id);
        questionRepository.deleteById(id);
    }

    // shortcut: loads every question text of the language in memory, fine for banks of a few thousand questions;
    // switch to a normalized indexed column if banks grow to hundreds of thousands.
    private Set<String> existingTexts(Language language) {
        return questionRepository.findByLanguage(language).stream()
                .map(q -> normalize(q.getText()))
                .collect(Collectors.toSet());
    }

    private static void requireLanguage(Language language) {
        if (language == null) {
            throw new IllegalArgumentException("Scegli la lingua delle domande");
        }
    }

    private static String normalize(String text) {
        return text.trim().toLowerCase(Locale.ROOT);
    }

    private static AdminQuestionDto toDto(Question q) {
        return new AdminQuestionDto(q.getId(), q.getText(), q.getCorrectAnswer(), q.getLanguage());
    }
}
