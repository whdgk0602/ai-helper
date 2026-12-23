package com.chaenggyeodeurim.medication;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderTextTest {

    @Test
    void compose_namesTheChildAndTheMed() {
        assertThat(ReminderText.compose("박지훈", List.of("혈압약"))).isEqualTo(
                "박지훈 님이 부탁한 약 알림이에요.\n혈압약 드실 시간이에요.\n약을 드신 다음, 아래 버튼을 한 번 눌러 주세요.");
    }

    @Test
    void compose_listsEveryMedAndAsksToTakeAll() {
        assertThat(ReminderText.compose("박지훈", List.of("혈압약", "당뇨약"))).isEqualTo(
                "박지훈 님이 부탁한 약 알림이에요.\n혈압약, 당뇨약 드실 시간이에요.\n약을 모두 드신 다음, 아래 버튼을 한 번 눌러 주세요.");
    }

    @Test
    void compose_withoutChildName_dropsTheFirstLine() {
        assertThat(ReminderText.compose(null, List.of("혈압약"))).startsWith("혈압약 드실 시간이에요.");
        assertThat(ReminderText.compose(" ", List.of("혈압약"))).startsWith("혈압약 드실 시간이에요.");
    }

    @Test
    void compose_neverExceedsKakaosLimitAndKeepsTheInstruction() {
        String many = ReminderText.compose("박지훈", Collections.nCopies(30, "아주긴이름의영양제"));
        assertThat(many).hasSizeLessThanOrEqualTo(200).contains("아주긴이름의영양제 외 29개").endsWith("한 번 눌러 주세요.");

        String longNames = ReminderText.compose("가".repeat(300), List.of("나".repeat(255), "다"));
        assertThat(longNames).hasSizeLessThanOrEqualTo(200).endsWith("한 번 눌러 주세요.");
    }
}
