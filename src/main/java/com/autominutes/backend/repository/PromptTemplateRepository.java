package com.autominutes.backend.repository;

import com.autominutes.backend.entity.PromptTemplate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PromptTemplateRepository extends JpaRepository<PromptTemplate, Long> {
  Optional<PromptTemplate> findByName(String name);
}
