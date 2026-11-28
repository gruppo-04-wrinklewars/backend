package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumableCategory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumableCategoryRepository extends JpaRepository<ConsumableCategory, Integer> {
}
