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
/** Copy original FAQ once. Later edits and withdrawals are never overwritten by the seed. */
@Configuration
public class PublicContentConfiguration {
 /**
  * Imports missing FAQ pages in a transaction and records a seed marker to prevent repeated imports.
  */
 @Bean @Order(40) CommandLineRunner originalFaq(StaticPageRepository pages,org.springframework.transaction.PlatformTransactionManager tx){return args->new TransactionTemplate(tx).executeWithoutResult(status->{
   if(pages.findBySlug("ww-faq-seed-v822").isPresent())return;
   try(BufferedReader reader=new BufferedReader(new InputStreamReader(new ClassPathResource("faq-original.tsv").getInputStream(),StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){String[] columns=line.split("\t");if(columns.length!=4)throw new IllegalStateException("FAQ seed non valido");String slug=decode(columns[0]);if(pages.findBySlug(slug).isEmpty()){StaticPage p=new StaticPage(slug,decode(columns[1]),decode(columns[2]));p.setMetaDescription(decode(columns[3]));pages.save(p);}}pages.save(new StaticPage("ww-faq-seed-v822","FAQ seed V8.2.2","Inizializzazione completata"));}catch(IOException ex){throw new IllegalStateException("Impossibile inizializzare le FAQ",ex);}
 });}
 private static String decode(String s){return new String(Base64.getDecoder().decode(s),StandardCharsets.UTF_8);}
}
