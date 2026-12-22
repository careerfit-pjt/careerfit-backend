package com.careerfit.global.aiclient;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.careerfit.global.aiclient.ResumeParseResult.Item;
import com.careerfit.global.aiclient.ResumeParseResult.Status;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** 가짜 AI 서버(JDK HttpServer)로 확인. 진짜 AI 서버는 안 부른다 (3-04) */
class ResumeParserClientTest {

    static final byte[] PDF = "%PDF-1.7\n샘플".getBytes(StandardCharsets.UTF_8);

    HttpServer server;
    final AtomicReference<String> received = new AtomicReference<>();

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** /resume/parse 에 status 와 body 로 답하는 가짜 서버. delayMillis 만큼 늦게 답함 */
    ResumeParserClient fakeServer(int status, String body, long delayMillis) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/resume/parse", exchange -> {
            received.set(exchange.getRequestHeaders().getFirst("Content-Type") + "\n"
                    + "Upgrade=" + exchange.getRequestHeaders().getFirst("Upgrade") + "\n"
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return client("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(2));
    }

    static ResumeParserClient client(String url, Duration readTimeout) {
        return new ResumeParserClient(RestClient.builder().baseUrl(url).build(), Duration.ofSeconds(1), readTimeout);
    }

    @Test
    void 줄을_받으면_OK와_적힌_순서대로() throws Exception {
        ResumeParserClient client = fakeServer(200, """
                {"data": {"parse_status": "rule_ok", "reason": null, "items": [
                  {"type": "career", "content": "  새빛소프트 플랫폼팀 2021.07 ~ 2025.09 "},
                  {"type": "skill", "content": "Java, Spring"}]}}
                """, 0);

        ResumeParseResult result = client.parse(PDF);

        assertThat(result.status()).isEqualTo(Status.OK);
        assertThat(result.reason()).isNull();
        assertThat(result.items()).containsExactly(
                new Item("career", "새빛소프트 플랫폼팀 2021.07 ~ 2025.09"), new Item("skill", "Java, Spring"));
        // multipart 의 file 칸으로 PDF 를 보냄 (FastAPI UploadFile 은 파일 이름이 있어야 받음)
        assertThat(received.get()).startsWith("multipart/form-data");
        assertThat(received.get()).contains("name=\"file\"", "filename=\"resume.pdf\"", "%PDF-1.7");
        // HTTP/2 업그레이드 요청을 붙이면 uvicorn 이 본문을 잃어 400 (진짜 AI 서버로 확인한 버그)
        assertThat(received.get()).contains("Upgrade=null");
    }

    @Test
    void ocr_칸이_없으면_false_true_면_true() throws Exception {
        assertThat(fakeServer(200, "{\"data\": {\"parse_status\": \"rule_ok\", \"items\": [{\"type\": \"skill\", \"content\": \"Java\"}]}}", 0)
                .parse(PDF).ocr()).isFalse();
        server.stop(0);
        assertThat(fakeServer(200, "{\"data\": {\"parse_status\": \"rule_ok\", \"ocr\": false, \"items\": [{\"type\": \"skill\", \"content\": \"Java\"}]}}", 0)
                .parse(PDF).ocr()).isFalse();
        server.stop(0);

        ResumeParseResult scanned = fakeServer(200, """
                {"data": {"parse_status": "rule_ok", "reason": null, "ocr": true,
                  "items": [{"type": "skill", "content": "Java, Spring"}]}}
                """, 0).parse(PDF);

        assertThat(scanned.status()).isEqualTo(Status.OK);
        assertThat(scanned.ocr()).isTrue();
        assertThat(scanned.items()).containsExactly(new Item("skill", "Java, Spring"));
    }

    @Test
    void 실패면_ocr_이_true_여도_false() throws Exception {
        assertThat(fakeServer(200, "{\"data\": {\"parse_status\": \"failed\", \"reason\": \"no_items\", \"ocr\": true, \"items\": []}}", 0)
                .parse(PDF)).isEqualTo(ResumeParseResult.failed("no_items"));
        server.stop(0);
        // 줄은 왔지만 규칙에 안 맞아 다 버려서 no_items 가 된 경우도
        assertThat(fakeServer(200, "{\"data\": {\"parse_status\": \"rule_ok\", \"ocr\": true, \"items\": [{\"type\": \"intro\", \"content\": \"자기소개\"}]}}", 0)
                .parse(PDF)).isEqualTo(ResumeParseResult.failed("no_items"));
    }

    @Test
    void AI가_못_읽었다고_하면_그_이유로_FAILED() throws Exception {
        ResumeParserClient client = fakeServer(200,
                "{\"data\": {\"parse_status\": \"failed\", \"reason\": \"no_text\", \"items\": []}}", 0);

        ResumeParseResult result = client.parse(PDF);

        assertThat(result.status()).isEqualTo(Status.FAILED);
        assertThat(result.reason()).isEqualTo("no_text");
        assertThat(result.items()).isEmpty();
    }

    @Test
    void AI_서버가_꺼져_있으면_ai_unavailable() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        ResumeParseResult result = client("http://127.0.0.1:" + closedPort, Duration.ofSeconds(2)).parse(PDF);

        assertThat(result).isEqualTo(ResumeParseResult.failed("ai_unavailable"));
    }

    @Test
    void 답이_늦으면_시간_제한에서_끊고_ai_unavailable() throws Exception {
        fakeServer(200, "{\"data\": {\"parse_status\": \"rule_ok\", \"items\": []}}", 3000);
        ResumeParserClient client = client("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(300));

        long start = System.nanoTime();
        ResumeParseResult result = client.parse(PDF);

        assertThat(result.reason()).isEqualTo("ai_unavailable");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void 오류_코드나_이상한_답이면_ai_unavailable() throws Exception {
        String[][] cases = {
                {"500", "{\"detail\": \"Internal Server Error\"}"},
                {"422", "{\"detail\": [{\"msg\": \"Field required\"}]}"},
                {"200", "<html>gateway</html>"},
                {"200", "{\"data\": null}"},
                {"200", "{\"result\": \"ok\"}"},
                {"200", "{\"data\": {\"items\": []}}"},
                {"200", "{\"data\": {\"parse_status\": 3}}"},
                {"200", "{\"data\": {\"parse_status\": \"llm_ok\", \"items\": []}}"},
                {"200", "[]"},
        };
        for (String[] c : cases) {
            ResumeParserClient client = fakeServer(Integer.parseInt(c[0]), c[1], 0);
            assertThat(client.parse(PDF)).as(c[0] + " " + c[1]).isEqualTo(ResumeParseResult.failed("ai_unavailable"));
            server.stop(0);
        }
    }

    @Test
    void 규칙에_안_맞는_줄은_버리고_남는_게_없으면_no_items() throws Exception {
        String tooLong = "가".repeat(2001);
        String justFits = "😀".repeat(2000);   // 코드포인트 2,000개 (char 로는 4,000개)
        ResumeParserClient client = fakeServer(200, """
                {"data": {"parse_status": "rule_ok", "items": [
                  {"type": "intro", "content": "자기소개"},
                  {"type": "skill", "content": "   "},
                  {"type": "skill", "content": null},
                  {"type": null, "content": "x"},
                  null,
                  {"type": "skill", "content": "a\\u0000b"},
                  {"type": "skill", "content": "%s"},
                  {"type": "CAREER", "content": "대문자 종류"},
                  {"type": "project", "content": "%s"}]}}
                """.formatted(tooLong, justFits), 0);

        assertThat(client.parse(PDF).items()).containsExactly(new Item("project", justFits));

        server.stop(0);
        client = fakeServer(200, """
                {"data": {"parse_status": "rule_ok", "items": [{"type": "intro", "content": "자기소개"}]}}
                """, 0);
        assertThat(client.parse(PDF)).isEqualTo(ResumeParseResult.failed("no_items"));
    }

    @Test
    void 줄은_200개까지만() throws Exception {
        String items = IntStream.range(0, 250)
                .mapToObj(i -> "{\"type\": \"skill\", \"content\": \"기술 " + i + "\"}")
                .collect(Collectors.joining(","));
        ResumeParserClient client = fakeServer(200,
                "{\"data\": {\"parse_status\": \"rule_ok\", \"items\": [" + items + "]}}", 0);

        ResumeParseResult result = client.parse(PDF);

        assertThat(result.items()).hasSize(200);
        assertThat(result.items().getLast().content()).isEqualTo("기술 199");
    }
}
