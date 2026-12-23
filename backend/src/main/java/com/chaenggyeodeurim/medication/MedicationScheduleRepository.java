package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MedicationScheduleRepository extends JpaRepository<MedicationSchedule, Long> {
    List<MedicationSchedule> findByParentId(Long parentId);

    List<MedicationSchedule> findByActiveTrue();

    List<MedicationSchedule> findByActiveTrueAndParent_User_Id(Long userId);

    void deleteByParentId(Long parentId);
}
