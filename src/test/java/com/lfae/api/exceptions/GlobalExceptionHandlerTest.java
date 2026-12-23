package com.lfae.api.exceptions;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Answers to errors that need a real server to happen. MockMvc never applies the upload limit, so the
 * 413 is checked here; the real upload through Tomcat is tested with the photos endpoint (part 8.6).
 */
class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void answersAnUploadOverTheLimitWith413() throws Exception {
        ResponseEntity<Object> response = handler.handleException(
                new MaxUploadSizeExceededException(2 * 1024 * 1024),
                new ServletWebRequest(new MockHttpServletRequest()));

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE);
        ProblemDetail body = (ProblemDetail) response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getProperties()).containsEntry("code", "IMAGE_TOO_LARGE");
    }
}
