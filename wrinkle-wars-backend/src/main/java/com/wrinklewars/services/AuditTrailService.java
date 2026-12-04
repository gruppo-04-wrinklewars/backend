package com.wrinklewars.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wrinklewars.entities.BackofficeAuditLog;
import com.wrinklewars.repositories.BackofficeAuditLogRepository;
import java.util.*;
import org.springframework.stereotype.Service;

/**
 * Append-only, structured before/after log for backoffice actions.
 * Password hashes, password inputs and secret credentials are never recorded.
 */
@Service
public class AuditTrailService {
    private final BackofficeAuditLogRepository repository;
    private final ObjectMapper json;
    public AuditTrailService(BackofficeAuditLogRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }
    /**
     * Identifies sensitive field names that must not appear in audit output.
     */
    private static boolean secret(String name) {
        String field = name.toLowerCase(Locale.ROOT);
        return field.contains("password") || field.contains("secret")
            || field.contains("token") || field.contains("avatardata")
            || field.contains("staffsetup") || field.equals("credentials");
    }
    /**
     * Produces an audit-safe representation of the supplied value.
     */
    public static Map<String,Object> safe(Map<String,?> source) {
        Map<String,Object> result = new LinkedHashMap<>();
        if (source != null) source.forEach((key,value) -> {
            if (!secret(key) && !key.startsWith("__")) result.put(key,value);
        });
        return result;
    }
    /**
     * Stores an administrative audit event with filtered before and after values.
     */
    public void record(Integer operatorId, String action, String table, String recordId,
                       Map<String,?> before, Map<String,?> after) {
        Map<String,Object> previous = safe(before), current = safe(after);
        Map<String,Object> changes = new LinkedHashMap<>();
        Set<String> names = new LinkedHashSet<>(previous.keySet());
        names.addAll(current.keySet());
        for (String name : names) {
            Object oldValue = previous.get(name), newValue = current.get(name);
            if (!Objects.equals(oldValue,newValue)) {
                Map<String,Object> difference = new LinkedHashMap<>();
                difference.put("before",oldValue);
                difference.put("after",newValue);
                changes.put(name,difference);
            }
        }
        Map<String,Object> report = new LinkedHashMap<>();
        report.put("before",previous);
        report.put("after",current);
        report.put("changes",changes);
        try {
            repository.save(new BackofficeAuditLog(operatorId,action,table,recordId,
                    json.writeValueAsString(report)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize audit details",ex);
        }
    }
}
