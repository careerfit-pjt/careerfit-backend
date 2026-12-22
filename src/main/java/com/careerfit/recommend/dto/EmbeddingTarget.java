package com.careerfit.recommend.dto;

import java.time.OffsetDateTime;

/** 좌표가 비어 있는 줄 하나 (4-02) */
public sealed interface EmbeddingTarget {

    long id();

    /** 좌표로 바꿀 글자. 빈 글자면 채우지 않고 건너뛴다 */
    String text();

    /** 요건 · 이력서 · 이력서 줄. 저장한 뒤 글자가 바뀌지 않는 줄이라 번호만 있으면 된다 */
    record Line(long id, String text) implements EmbeddingTarget {
    }

    /** 부문. 계산하는 사이 공고 제목 · 키워드가 바뀌었는지 보려고 같이 들고 있는다 */
    record Position(long id, String text, long postingId, String title, String keywords) implements EmbeddingTarget {
    }

    /** 가입 폼 (id = 회원 번호). 계산하는 사이 폼을 다시 저장했는지 updated_at 으로 본다 */
    record Profile(long id, String text, OffsetDateTime updatedAt) implements EmbeddingTarget {
    }
}
