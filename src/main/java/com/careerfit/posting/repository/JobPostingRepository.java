package com.careerfit.posting.repository;

import com.careerfit.posting.entity.JobPosting;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    Optional<JobPosting> findByExternalId(String externalId);
}
