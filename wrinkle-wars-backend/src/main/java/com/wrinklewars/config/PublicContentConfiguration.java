package com.wrinklewars.config;
import com.wrinklewars.entities.StaticPage;
import com.wrinklewars.repositories.StaticPageRepository;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.support.TransactionTemplate;
/** Seeds the original FAQ and applies narrowly scoped content updates without restoring withdrawals. */
@Configuration
public class PublicContentConfiguration {
 /**
  * Imports missing FAQ pages in a transaction and records a seed marker to prevent repeated imports.
  */
 @Bean @Order(40) CommandLineRunner originalFaq(StaticPageRepository pages,org.springframework.transaction.PlatformTransactionManager tx){return args->new TransactionTemplate(tx).executeWithoutResult(status->{
   if(pages.findBySlug("ww-faq-seed-v822").isPresent())return;
   try(BufferedReader reader=new BufferedReader(new InputStreamReader(new ClassPathResource("faq-original.tsv").getInputStream(),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){String[] columns=line.split("\t");if(columns.length!=4)throw new IllegalStateException("FAQ seed non valido");String slug=decode(columns[0]);if(pages.findBySlug(slug).isEmpty()){StaticPage p=new StaticPage(slug,decode(columns[1]),decode(columns[2]));p.setMetaDescription(decode(columns[3]));pages.save(p);}}pages.save(new StaticPage("ww-faq-seed-v822","FAQ seed V8.2.2","Inizializzazione completata"));}catch(IOException ex){throw new IllegalStateException("Impossibile inizializzare le FAQ",ex);}
 });}
 /** Updates unchanged legacy registration FAQs once, preserving staff edits and withdrawals. */
 @Bean @Order(41) CommandLineRunner registrationFaqUpdate(StaticPageRepository pages,org.springframework.transaction.PlatformTransactionManager tx){return args->new TransactionTemplate(tx).executeWithoutResult(status->{
   final String marker="ww-faq-be94-registration";
   if(pages.findBySlug(marker).isPresent())return;
   try {
     var current=readFaqRows("faq-original.tsv");
     for(var entry:readFaqRows("faq-be94-previous.tsv").entrySet()) {
       String slug=entry.getKey();FaqRow previous=entry.getValue();FaqRow next=java.util.Objects.requireNonNull(current.get(slug));
       var existing=pages.findBySlugForUpdate(slug);
       if(existing.isEmpty())continue; // A withdrawn FAQ must never be recreated.
       StaticPage p=existing.get();
       if(next.matches(p))continue; // Already seeded or upgraded.
       if(!previous.matches(p)||!java.util.Objects.equals(p.getCreatedAt(),p.getUpdatedAt())||p.getPublishAt()!=null||p.getExpireAt()!=null) {
         System.getLogger(PublicContentConfiguration.class.getName()).log(System.Logger.Level.WARNING,"Registration FAQ left unchanged; staff review required: {0}",slug);
         continue;
       }
       p.setTitle(next.title());p.setContent(next.content());p.setUpdatedAt(java.time.Instant.now());pages.save(p);
     }
     pages.save(new StaticPage(marker,"FAQ registration update","BE-94 registration update completed"));
   }catch(IOException ex){throw new IllegalStateException("Could not apply the registration FAQ update",ex);}
 });}
 /** Updates unedited trade FAQs once, including group labels, without restoring withdrawals. */
 @Bean @Order(42) CommandLineRunner tradeFaqUpdate(StaticPageRepository pages,org.springframework.transaction.PlatformTransactionManager tx){return args->new TransactionTemplate(tx).executeWithoutResult(status->{
   final String marker="ww-faq-be95-trades";
   if(pages.findBySlug(marker).isPresent())return;
   try {
     var current=readFaqRows("faq-original.tsv");
     for(var entry:readFaqRows("faq-be95-previous.tsv").entrySet()) {
       String slug=entry.getKey();FaqRow previous=entry.getValue();FaqRow next=java.util.Objects.requireNonNull(current.get(slug));
       var existing=pages.findBySlugForUpdate(slug);
       if(existing.isEmpty())continue;
       StaticPage p=existing.get();if(next.matches(p))continue;
       if(!previous.matches(p)||!java.util.Objects.equals(p.getCreatedAt(),p.getUpdatedAt())||p.getPublishAt()!=null||p.getExpireAt()!=null) {
         System.getLogger(PublicContentConfiguration.class.getName()).log(System.Logger.Level.WARNING,"Trade FAQ left unchanged; staff review required: {0}",slug);
         continue;
       }
       p.setTitle(next.title());p.setContent(next.content());p.setMetaDescription(next.group());p.setUpdatedAt(java.time.Instant.now());pages.save(p);
     }
     pages.save(new StaticPage(marker,"FAQ trade update","BE-95 trade update completed"));
   }catch(IOException ex){throw new IllegalStateException("Could not apply the trade FAQ update",ex);}
 });}
 /** Updates only the audited BE-91 answers; an edited or withdrawn FAQ is never overwritten or restored. */
 @Bean @Order(43) CommandLineRunner contentFaqUpdate(StaticPageRepository pages,org.springframework.transaction.PlatformTransactionManager tx){return args->new TransactionTemplate(tx).executeWithoutResult(status->{
   final String marker="ww-faq-be91-content";
   if(pages.findBySlug(marker).isPresent())return;
   try {
     var current=readFaqRows("faq-original.tsv");
     for(var entry:readFaqRows("faq-be91-previous.tsv").entrySet()) {
       String slug=entry.getKey();FaqRow previous=entry.getValue();FaqRow next=java.util.Objects.requireNonNull(current.get(slug));
       if(!java.util.Objects.equals(previous.title(),next.title())||!java.util.Objects.equals(previous.group(),next.group()))
         throw new IllegalStateException("BE-91 update must preserve title and group: "+slug);
       var existing=pages.findBySlugForUpdate(slug);
       if(existing.isEmpty())continue;
       StaticPage p=existing.get();if(next.matches(p))continue;
       if(!previous.matches(p)||!java.util.Objects.equals(p.getCreatedAt(),p.getUpdatedAt())||p.getPublishAt()!=null||p.getExpireAt()!=null) {
         System.getLogger(PublicContentConfiguration.class.getName()).log(System.Logger.Level.WARNING,"BE-91 FAQ left unchanged; staff review required: {0}",slug);
         continue;
       }
       p.setContent(next.content());p.setUpdatedAt(java.time.Instant.now());pages.save(p);
     }
     pages.save(new StaticPage(marker,"FAQ content update","BE-91 content update completed"));
   }catch(IOException ex){throw new IllegalStateException("Could not apply the BE-91 FAQ update",ex);}
 });}
 private record FaqRow(String title,String content,String group) {
   boolean matches(StaticPage p){return java.util.Objects.equals(title,p.getTitle())&&java.util.Objects.equals(content,p.getContent())&&java.util.Objects.equals(group,p.getMetaDescription());}
 }
 private static java.util.Map<String,FaqRow> readFaqRows(String resource)throws IOException {
   var rows=new java.util.LinkedHashMap<String,FaqRow>();
   try(var reader=new BufferedReader(new InputStreamReader(new ClassPathResource(resource).getInputStream(),StandardCharsets.UTF_8))) {
     String line;while((line=reader.readLine())!=null){String[] columns=line.split("\t",-1);if(columns.length!=4)throw new IllegalStateException("Invalid FAQ data: "+resource);
       if(rows.putIfAbsent(decode(columns[0]),new FaqRow(decode(columns[1]),decode(columns[2]),decode(columns[3])))!=null)throw new IllegalStateException("Duplicate FAQ slug: "+resource);
     }
   }
   return rows;
 }
 private static String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
}
