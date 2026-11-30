package com.wrinklewars.controllers;
import com.wrinklewars.security.*;
import com.wrinklewars.entities.*;
import com.wrinklewars.services.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/backoffice")
public class BackofficeController {
 private final BackofficeAuthorizationService access;
 private final BackofficeArchiveService archive;
 public BackofficeController(BackofficeAuthorizationService access,BackofficeArchiveService archive){
  this.access=access;this.archive=archive;
 }
 @GetMapping("/me") public Map<String,Object> me(HttpServletRequest req){UserAccount u=access.require(req);
  return Map.of("id",u.getId(),"role",access.role(u),"username",u.getUsername());}
 @GetMapping("/tables") public List<Map<String,Object>> tables(HttpServletRequest req){access.require(req);return archive.tables();}
 @GetMapping("/data/{table}") public Map<String,Object> rows(@PathVariable String table,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size,HttpServletRequest req){
  return archive.list(table,page,size,access.require(req).getId());}
 @PostMapping("/data/{table}") public Map<String,Object> create(@PathVariable String table,@RequestBody Map<String,Object> body,HttpServletRequest req){
  return archive.create(table,body,access.require(req).getId());}
 @PutMapping("/data/{table}/{id}") public Map<String,Object> edit(@PathVariable String table,@PathVariable String id,
    @RequestBody Map<String,Object> body,HttpServletRequest req){return archive.update(table,id,body,access.require(req).getId());}
 @DeleteMapping("/data/{table}/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
 public void remove(@PathVariable String table,@PathVariable String id,HttpServletRequest req){
  archive.delete(table,id,access.require(req).getId());}
}
