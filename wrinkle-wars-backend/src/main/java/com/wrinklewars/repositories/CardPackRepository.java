package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardPack;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CardPackRepository extends JpaRepository<CardPack, Integer> {
    Optional<CardPack> findByName(String name);
}
