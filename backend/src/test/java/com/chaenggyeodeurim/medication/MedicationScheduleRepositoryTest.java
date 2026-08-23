package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MedicationScheduleRepositoryTest {

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByParentId_and_findByActiveTrue() {
        User user = userRepository.save(new User("kakao-1", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));

        MedicationSchedule active = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationSchedule inactive = new MedicationSchedule(parent, "영양제", LocalTime.of(9, 0), Set.of(DayOfWeek.TUESDAY));
        inactive.setActive(false);
        scheduleRepository.save(active);
        scheduleRepository.save(inactive);

        List<MedicationSchedule> byParent = scheduleRepository.findByParentId(parent.getId());
        List<MedicationSchedule> activeOnes = scheduleRepository.findByActiveTrue();

        assertThat(byParent).hasSize(2);
        assertThat(activeOnes).extracting(MedicationSchedule::getMedName).containsExactly("혈압약");
    }
}
