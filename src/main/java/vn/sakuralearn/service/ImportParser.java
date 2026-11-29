package vn.sakuralearn.service;

import java.io.InputStream;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.databind.json.JsonMapper;

/** Parse tệp nhập JSON với giới hạn kích thước/độ sâu (mọi chuỗi là dữ liệu KHÔNG TIN CẬY — BE.md §4.7). */
final class ImportParser {
    private static final JsonMapper MAPPER = JsonMapper.builder(tools.jackson.core.json.JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(16).maxStringLength(200_000).maxNumberLength(32).build())
            .build()).build();

    private ImportParser() {}

    static LessonAdminService.ImportFile parse(InputStream in) { return MAPPER.readValue(in, LessonAdminService.ImportFile.class); }
}
