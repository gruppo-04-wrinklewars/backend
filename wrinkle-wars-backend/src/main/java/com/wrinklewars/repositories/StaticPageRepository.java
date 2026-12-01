package com.wrinklewars.repositories;

import com.wrinklewars.entities.StaticPage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaticPageRepository extends JpaRepository<StaticPage, Integer> {
    java.util.Optional<StaticPage> findBySlug(String slug);
}
