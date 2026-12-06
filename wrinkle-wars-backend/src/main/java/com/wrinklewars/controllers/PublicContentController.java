package com.wrinklewars.controllers;
import com.wrinklewars.dto.PlayerApiContracts.PublicationResponse;
import com.wrinklewars.repositories.StaticPageRepository;
import java.util.*;
import org.springframework.web.bind.annotation.*;
/**
 * Exposes currently available public content, including FAQs and scheduled announcements.
 */
@RestController @RequestMapping("/api/public")
public class PublicContentController {
 private final StaticPageRepository pages;
 public PublicContentController(StaticPageRepository pages){this.pages=pages;}
 @GetMapping("/publications") public List<PublicationResponse> publications(){return pages.publicAt(java.time.Instant.now()).stream().sorted(Comparator.comparing((com.wrinklewars.entities.StaticPage p)->p.getSlug().startsWith("faq-")?0:1).thenComparing(p->p.getSlug().startsWith("faq-")?p.getCreatedAt():p.getUpdatedAt(),Comparator.naturalOrder()).thenComparing(com.wrinklewars.entities.StaticPage::getId)).map(p->new PublicationResponse(p.getId(),p.getSlug().startsWith("faq-")?"faq":"annuncio",p.getTitle(),p.getContent(),Objects.toString(p.getMetaDescription(),"Aggiornamenti del Circolo | FAQ | Domande e risposte"))).toList();}
}
