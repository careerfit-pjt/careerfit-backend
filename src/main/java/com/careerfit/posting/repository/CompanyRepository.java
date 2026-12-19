package com.careerfit.posting.repository;

import java.util.Optional;

import com.careerfit.posting.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    Optional<Company> findBySaraminCompanyId(String saraminCompanyId);
}
