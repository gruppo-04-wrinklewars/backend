package com.wrinklewars.repositories;

import com.wrinklewars.entities.CardTransfer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CardTransferRepository extends JpaRepository<CardTransfer, Long> {
}
