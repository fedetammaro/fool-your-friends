package io.github.fedetammaro.fyf.web;

import io.github.fedetammaro.fyf.dto.rest.AdminQuestionDto;
import io.github.fedetammaro.fyf.dto.rest.AdminQuestionPageDto;
import io.github.fedetammaro.fyf.dto.rest.UploadReportDto;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.service.QuestionAdminService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * API of the admin page. The password is checked by
 * {@link AdminPasswordInterceptor} before requests get here (see
 * {@code WebConfig}).
 */
@RestController
@RequestMapping("/api/admin/questions")
public class AdminController {

    public record NewQuestionRequest(String text, String correctAnswer, Language language) {
    }

    private final QuestionAdminService questionAdminService;

    public AdminController(QuestionAdminService questionAdminService) {
        this.questionAdminService = questionAdminService;
    }

    @GetMapping
    public AdminQuestionPageDto list(@RequestParam(defaultValue = "") String q,
                                     @RequestParam(required = false) Language language,
                                     @RequestParam(defaultValue = "0") int page) {
        return questionAdminService.list(q, language, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminQuestionDto add(@RequestBody NewQuestionRequest request) {
        return questionAdminService.add(request.text(), request.correctAnswer(), request.language());
    }

    @PostMapping("/upload")
    public UploadReportDto upload(@RequestPart("file") MultipartFile file,
                                  @RequestParam Language language) throws IOException {
        return questionAdminService.importFile(file.getBytes(), language);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        questionAdminService.delete(id);
    }
}
