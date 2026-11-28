package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/** Append-only audit record of an administrative action. */
@Entity @Table(name="backoffice_audit_logs",indexes={@Index(name="idx_adminlog_date",columnList="operated_at"),@Index(name="idx_adminlog_user",columnList="operator_id")})
public class BackofficeAuditLog {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="operator_id",nullable=false) private Integer operatorId;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="operator_id",insertable=false,updatable=false,foreignKey=@ForeignKey(name = "fk_backoffice_audit_logs_operator_id")) private UserAccount operator;
 @Column(nullable=false,length=15) private String operation;
 @Column(nullable=false,length=80) private String tableName;
 @Column(nullable=false,length=64) private String recordId;
 @Column(columnDefinition="text") private String details;
 @Column(nullable=false) private Instant operatedAt;
 protected BackofficeAuditLog(){}
 public BackofficeAuditLog(Integer uid,String operation,String table,String id,String details){operatorId=uid;this.operation=operation;
  tableName=table;recordId=id;this.details=details;operatedAt=Instant.now();}
 public Long getId(){return id;}
 public Integer getOperatorId(){return operatorId;}
 public String getOperation(){return operation;}
 public String getTableName(){return tableName;}
 public String getRecordId(){return recordId;}
 public String getDetails(){return details;}
 public Instant getOperatedAt(){return operatedAt;}
}
