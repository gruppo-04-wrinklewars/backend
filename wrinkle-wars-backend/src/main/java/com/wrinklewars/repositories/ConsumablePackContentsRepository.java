package com.wrinklewars.repositories;

import com.wrinklewars.entities.ConsumablePackContents;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsumablePackContentsRepository extends JpaRepository<ConsumablePackContents, Integer> {
}
