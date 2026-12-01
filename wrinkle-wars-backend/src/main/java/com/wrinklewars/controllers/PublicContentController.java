package com.wrinklewars.controllers;
import com.wrinklewars.repositories.StaticPageRepository;
import java.util.*;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/public")
public class PublicContentController {
 private final StaticPageRepository pages;
 public PublicContentController(StaticPageRepository pages){this.pages=pages;}
 @GetMapping("/publications") public List<Map<String,Object>> publications(){return pages.findAll().stream().filter(p->p.getSlug().startsWith("faq-")||p.getSlug().startsWith("annuncio-")).sorted(Comparator.comparing((com.wrinklewars.entities.StaticPage p)->p.getSlug().startsWith("faq-")?0:1).thenComparing(p->p.getSlug().startsWith("faq-")?p.getCreatedAt():p.getUpdatedAt(),Comparator.naturalOrder()).thenComparing(com.wrinklewars.entities.StaticPage::getId)).map(p->Map.<String,Object>of("id",p.getId(),"kind",p.getSlug().startsWith("faq-")?"faq":"annuncio","title",p.getTitle(),"content",p.getContent(),"group",Objects.toString(p.getMetaDescription(),"Aggiornamenti del Circolo | FAQ | Domande e risposte"))).toList();}
}
