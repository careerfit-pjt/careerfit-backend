package com.careerfit.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;

/**
 * 업로드 크기 초과(413)는 컨트롤러를 찾기 전에 나서, CORS 를 MVC 설정으로 두면 허용 헤더가 안 붙는다.
 * 그러면 브라우저가 응답을 막아 화면에 "PDF는 10MB까지" 대신 알 수 없는 네트워크 오류가 뜬다.
 * MockMvc 는 업로드 한도를 검사하지 않아서 진짜 서버를 띄워 확인한다
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CorsUploadLimitTest {

    private static final String FRONT = "http://localhost:5173";
    private static final String BOUNDARY = "cors-upload-limit-test";

    @LocalServerPort
    int port;

    @Test
    void 이력서가_10MB를_넘어_413이어도_허용_헤더가_붙어서_화면이_에러를_읽을_수_있다() throws Exception {
        byte[] body = multipart(new byte[10 * 1024 * 1024 + 1]);
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/resumes"))
                .header(HttpHeaders.ORIGIN, FRONT)
                .header(HttpHeaders.CONTENT_TYPE, "multipart/form-data; boundary=" + BOUNDARY)
                .expectContinue(true)   // 브라우저처럼 본문을 다 보내기 전에 서버가 413 으로 답할 수 있게
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(413);
            assertThat(response.headers().firstValue(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).contains(FRONT);
            assertThat(response.body()).contains("FILE_TOO_LARGE");
        }
    }

    private static byte[] multipart(byte[] file) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(("--" + BOUNDARY + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"big.pdf\"\r\n"
                + "Content-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(file);
        out.writeBytes(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }
}
