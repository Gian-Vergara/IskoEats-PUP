package com.iskoeats.reports;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SupportReportRepository extends JpaRepository<SupportReport, Long> {
    List<SupportReport> findAllByOrderByCreatedAtDescIdDesc();
}
