package com.safesense.repository;

import com.safesense.model.ReportUpvote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReportUpvoteRepository extends JpaRepository<ReportUpvote, Long> {

    Optional<ReportUpvote> findByReportIdAndUserId(Long reportId, Long userId);

    @Query("select u.report.id from ReportUpvote u where u.user.id = :userId and u.report.id in :reportIds")
    List<Long> findUpvotedReportIds(@Param("userId") Long userId, @Param("reportIds") Collection<Long> reportIds);
}
