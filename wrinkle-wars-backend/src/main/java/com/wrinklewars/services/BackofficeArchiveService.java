package com.wrinklewars.services;
import com.wrinklewars.entities.*;
import jakarta.persistence.*;
import jakarta.persistence.metamodel.EntityType;
import java.lang.reflect.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** JPA metamodel editor without user-supplied SQL or JPQL queries. */
@Service public class BackofficeArchiveService {
 private final EntityManager em;
 private final AuditTrailService auditTrail;
 private final AccountService accounts;
 public BackofficeArchiveService(EntityManager em,AuditTrailService auditTrail,AccountService accounts){
  this.em=em;this.auditTrail=auditTrail;this.accounts=accounts;
 }
 private static final Set<String> USER_REFERENCES=Set.of(
    "userId","operatorId","authorId","senderId","recipientId",
    "challengerId","opponentId","winnerId","previousOwnerId","newOwnerId");
 private static final Set<String> INDIRECT_REFERENCES=Set.of(
    "deckId","cardInstanceId","purchaseId","tradeId","challengeId","ticketId");
 private final Set<String> privateNames=Set.of("passwordHash","avatarData","avatarType","avatarUpdatedAt","staffSetupRequired","gameInitialized","bootstrapIdentity","erasedOpponentSlotKey");
 private final Set<String> immutableTables=Set.of("backoffice_audit_logs","privacy_acceptances","consent_history","roles",
     "factions","faction_advantages","rarities","game_modes","card_types","consumable_categories",
     "card_packs","elder_pack_contents","consumable_pack_contents","transaction_types","consumable_cards",
     "challenges","active_battles","challenge_card_snapshots","trades","offered_trade_cards",
     "accepted_trade_cards","requested_trade_cards","card_transfer_history","credit_transactions",
     "card_instances","decks","deck_compositions","pack_purchases","pack_purchase_cards",
     "elder_cards","cookie_preferences","ticket_replies","note_types","support_messages");
 private static final Set<String> PROTECTED_USER_FIELDS=Set.of("creditBalance","dailyStreak","lastLoginAt","createdAt","updatedAt");
 static boolean protectedField(Class<?> type,String name){
   return Set.of("deletedAt","deactivatedAt").contains(name) ||
       (type==UserAccount.class && PROTECTED_USER_FIELDS.contains(name)) ||
       (type==CardCatalog.class && Set.of("cardTypeId","createdAt","updatedAt").contains(name));
 }
 private boolean mapped(Field f){return !Modifier.isStatic(f.getModifiers())&&!Modifier.isTransient(f.getModifiers())
     && !f.isAnnotationPresent(Transient.class)&&!f.isAnnotationPresent(ManyToOne.class)
     && !f.isAnnotationPresent(OneToMany.class)&&!f.isAnnotationPresent(OneToOne.class)
     && !f.isAnnotationPresent(ManyToMany.class)&&!privateNames.contains(f.getName());}
 private Class<?> entity(String table){
   return em.getMetamodel().getEntities().stream().filter(t->t.getJavaType().getPackageName().equals("com.wrinklewars.entities"))
     .map(EntityType::getJavaType).filter(type->{Table t=type.getAnnotation(Table.class);return t!=null&&t.name().equals(table);})
     .findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Tabella non gestita"));
 }
 private List<Field> fields(Class<?> type){return Arrays.stream(type.getDeclaredFields()).filter(this::mapped).toList();}
 private static Object value(Object bean,Field f){try{f.setAccessible(true);return f.get(bean);}catch(Exception ex){throw new IllegalStateException(ex);}}
 private Field idField(Class<?> type){return fields(type).stream().filter(f->f.isAnnotationPresent(Id.class)).findFirst()
    .orElseThrow(()->new ResponseStatusException(HttpStatus.CONFLICT,"Entità senza ID semplice"));}
 private static boolean number(Class<?> type){return Number.class.isAssignableFrom(type)||type.isPrimitive()&&type!=boolean.class;}
 private static String kind(Class<?> type){if(type==String.class)return "text";
    if(type==boolean.class||type==Boolean.class)return "boolean";
    if(type==Instant.class||type==LocalDate.class||type==LocalDateTime.class)return "date";
    if(number(type))return "number";return "unsupported";}
 public List<Map<String,Object>> tables(){
  return em.getMetamodel().getEntities().stream().map(EntityType::getJavaType)
    .filter(t->t.getPackageName().equals("com.wrinklewars.entities")&&t.isAnnotationPresent(Table.class))
    .sorted(Comparator.comparing(t->t.getAnnotation(Table.class).name()))
    .map(t->{String table=t.getAnnotation(Table.class).name();
      List<Map<String,Object>> columns=fields(t).stream().filter(f->!"unsupported".equals(kind(f.getType())))
        .map(f->{Column c=f.getAnnotation(Column.class);Map<String,Object> m=new LinkedHashMap<>();
          m.put("name",f.getName());m.put("type",kind(f.getType()));m.put("primaryKey",f.isAnnotationPresent(Id.class));
          m.put("required",c!=null&&!c.nullable());m.put("maxLength",c==null?255:c.length());
          m.put("editable",!immutableTables.contains(table)&&!protectedField(t,f.getName())&&!f.isAnnotationPresent(Id.class)&&!f.isAnnotationPresent(Version.class)
             &&(c==null||c.updatable()));
          m.put("assignedId",f.isAnnotationPresent(Id.class)&&!f.isAnnotationPresent(GeneratedValue.class));return m;})
        .toList();
      Map<String,Object> result=new LinkedHashMap<>();result.put("name",table);result.put("fields",columns);
      result.put("readOnly",immutableTables.contains(table));result.put("allowCreate",!immutableTables.contains(table)&&!Set.of("users","cards").contains(table));
      result.put("allowDelete",!immutableTables.contains(table)&&!table.equals("cards"));
      return result;}).toList();
 }
 private Object id(String raw,Class<?> type){try{
  if(type==Integer.class)return Integer.valueOf(raw);if(type==Long.class)return Long.valueOf(raw);
  throw new IllegalArgumentException();
 }catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"ID non valido");}}
 public Map<String,Object> row(Object obj){Map<String,Object> result=new LinkedHashMap<>();
  for(Field f:fields(obj.getClass())){if("unsupported".equals(kind(f.getType())))continue;
   Object v=value(obj,f);result.put(f.getName(),v==null?null:v instanceof java.time.temporal.TemporalAccessor?v.toString():v);}
  return result;
 }
 @Transactional(readOnly=true)
 public Map<String,Object> list(String table,int page,int size,Integer operator){Class<?> clazz=entity(table);
  int current=BackofficeQueryService.page(page,size,org.springframework.data.domain.Sort.unsorted()).getPageNumber();
  String name=em.getMetamodel().entity(clazz).getName();
  var rows=em.createQuery("select e from "+name+" e order by e."+idField(clazz).getName()+" desc",clazz)
    .setFirstResult(current*size).setMaxResults(size).getResultList().stream().map(bean->{
       Map<String,Object> result=row(bean);
       result.put("__canManage",mayManageEntity(operator,bean));
       return result;
     }).toList();
  Long total=em.createQuery("select count(e) from "+name+" e",Long.class).getSingleResult();
  return Map.of("items",rows,"total",total,"page",current,"size",size,"totalPages",(total+size-1)/size);
 }
 private Object converted(Object value,Class<?> t){if(value==null||"".equals(value))return null;
  try{String s=String.valueOf(value);
   if(t==String.class)return s;
   if(t==Integer.class||t==int.class)return Integer.parseInt(s);
   if(t==Long.class||t==long.class)return Long.parseLong(s);
   if(t==Short.class||t==short.class)return Short.parseShort(s);
   if(t==Double.class||t==double.class)return Double.parseDouble(s);
   if(t==BigDecimal.class)return new BigDecimal(s);
   if(t==Boolean.class||t==boolean.class){if(!s.equalsIgnoreCase("true")&&!s.equalsIgnoreCase("false"))throw new IllegalArgumentException();return Boolean.parseBoolean(s);}
   if(t==Instant.class)return Instant.parse(s);
   if(t==LocalDate.class)return LocalDate.parse(s);
   if(t==LocalDateTime.class)return LocalDateTime.parse(s);
  }catch(RuntimeException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Valore non valido per "+t.getSimpleName());}
  throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Tipo campo non supportato");
 }
 private void assign(Object bean,Map<String,Object> changes,boolean create){
  Map<String,Field> allowed=fields(bean.getClass()).stream()
    .filter(f->!protectedField(bean.getClass(),f.getName()))
    .filter(f->(!f.isAnnotationPresent(Id.class)||(create&&!f.isAnnotationPresent(GeneratedValue.class)))&&!f.isAnnotationPresent(Version.class)
      &&!"unsupported".equals(kind(f.getType()))
      &&(f.getAnnotation(Column.class)==null||(create?f.getAnnotation(Column.class).insertable():f.getAnnotation(Column.class).updatable())))
    .collect(Collectors.toMap(Field::getName,f->f));
  for(var entry:changes.entrySet()){
    Field f=allowed.get(entry.getKey());
    if(f==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Campo non modificabile: "+entry.getKey());
    try{
      Object convertedValue=converted(entry.getValue(),f.getType());
      Column column=f.getAnnotation(Column.class);
      if(convertedValue==null&&(f.getType().isPrimitive()||(column!=null&&!column.nullable())))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Campo obbligatorio: "+f.getName());
      if(convertedValue instanceof String text&&column!=null&&!"text".equalsIgnoreCase(column.columnDefinition())&&text.length()>column.length())
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Campo troppo lungo: "+f.getName());
      f.setAccessible(true);f.set(bean,convertedValue);
    }catch(IllegalAccessException ex){throw new IllegalStateException(ex);}
  }
  if(create){for(Field f:allowed.values()){
    if(f.getType()==Instant.class&&value(bean,f)==null&&
       Set.of("createdAt","updatedAt","purchasedAt","recordedAt","operatedAt").contains(f.getName())){
      try{f.setAccessible(true);f.set(bean,Instant.now());}catch(Exception ex){throw new IllegalStateException(ex);}
    }
  }}
 }
 /** Owners manage everyone; admins cannot edit owners; developers cannot edit admins or owners. */
 private int rank(Integer roleId) {
   if (roleId == null) return -1;
   Role role=em.find(Role.class,roleId);
   if(role==null)return -1;
   return switch(role.getName().toUpperCase(Locale.ROOT)) {
     case "OWNER" -> 3;
     case "ADMIN" -> 2;
     case "DEVELOPER" -> 1;
     default -> 0;
   };
 }
 private int operatorRank(Integer operator) {
   UserAccount user=em.find(UserAccount.class,operator);
   if(user==null)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Operatore non valido");
   return rank(user.getRoleId());
 }
 private boolean mayManage(Integer operator,UserAccount target) {
   int actor=operatorRank(operator);
   return actor>0 && actor>=rank(target.getRoleId());
 }
 void requireUserPermission(Integer operator,UserAccount target,Integer resultingRoleId) {
   int actor=operatorRank(operator);
   if(actor==0 || actor<rank(target.getRoleId()) ||
      (resultingRoleId!=null && actor<rank(resultingRoleId)))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Non hai il permesso di modificare questo account o assegnare questo ruolo");
 }
 /** Resolve indirect ownership (e.g. a deck composition belongs to its deck's player). */
 private List<Integer> relatedUsers(String reference,int rawId) {
   return switch(reference){
     case "deckId" -> {
       Deck d=em.find(Deck.class,(long)rawId);
       yield d==null?List.of():List.of(d.getUserId());
     }
     case "cardInstanceId" -> {
       CardInstance card=em.find(CardInstance.class,(long)rawId);
       yield card==null?List.of():List.of(card.getUserId());
     }
     case "purchaseId" -> {
       PackPurchase p=em.find(PackPurchase.class,(long)rawId);
       yield p==null?List.of():List.of(p.getUserId());
     }
     case "tradeId" -> {
       Trade trade=em.find(Trade.class,(long)rawId);
       yield trade==null?List.of():java.util.stream.Stream.of(trade.getSenderId(),trade.getRecipientId()).filter(Objects::nonNull).toList();
     }
     case "challengeId" -> {
       Challenge challenge=em.find(Challenge.class,(long)rawId);
       yield challenge==null?List.of():java.util.stream.Stream.of(challenge.getChallengerId(),challenge.getOpponentId()).filter(Objects::nonNull).toList();
     }
     case "ticketId" -> {
       SupportMessage message=em.find(SupportMessage.class,(long)rawId);
       yield message==null||message.getUserId()==null?List.of():List.of(message.getUserId());
     }
     default -> List.of();
   };
 }
 private boolean referenceAllowed(int actor,String field,int id){
   List<Integer> ids=USER_REFERENCES.contains(field)?List.of(id):relatedUsers(field,id);
   for(Integer userId:ids){
     UserAccount related=em.find(UserAccount.class,userId);
     if(related!=null && actor<rank(related.getRoleId()))return false;
   }
   return true;
 }
 /** Prevent changing records owned by or referring to more privileged staff, not just the users row. */
 private boolean mayManageEntity(Integer operator,Object bean) {
   int actor=operatorRank(operator);
   if(bean instanceof UserAccount user)return !user.isDeleted() && mayManage(operator,user);
   for(Field field:fields(bean.getClass())){
     String name=field.getName();
     if(!USER_REFERENCES.contains(name)&&!INDIRECT_REFERENCES.contains(name))continue;
     Object raw=value(bean,field);
     if(raw instanceof Number n&&!referenceAllowed(actor,name,n.intValue()))return false;
   }
   return actor>0;
 }
 private void requireEntityScope(Integer operator,Object bean) {
   if(!mayManageEntity(operator,bean))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Non puoi modificare i dati collegati a un account di ruolo superiore");
 }
 private void requireNewReferences(Integer operator,Map<String,Object> changes) {
   int actor=operatorRank(operator);
   for(var entry:changes.entrySet()) {
     String name=entry.getKey();
     if((!USER_REFERENCES.contains(name)&&!INDIRECT_REFERENCES.contains(name))||entry.getValue()==null)continue;
     try{
       int id=Integer.parseInt(String.valueOf(entry.getValue()));
       if(!referenceAllowed(actor,name,id))
         throw new ResponseStatusException(HttpStatus.FORBIDDEN,
           "Non puoi collegare un record a dati di un account di ruolo superiore");
     }catch(NumberFormatException ex){
       throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Riferimento non valido");
     }
   }
 }
 public void requireUserScope(Integer operator,Integer userId) {
   if(userId==null)return;
   UserAccount target=em.find(UserAccount.class,userId);
   if(target!=null && operatorRank(operator)<rank(target.getRoleId()))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Non puoi modificare informazioni appartenenti a questo account");
 }
 void forbidPasswords(Map<String,Object> changes) {
   if(changes.keySet().stream().anyMatch(field ->
      field.toLowerCase(Locale.ROOT).contains("password")))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Le password non possono essere create o modificate dal backoffice");
 }
 private void validateCatalog(Object bean) {
   if(bean instanceof ElderCard card && (card.getAtk()==null||card.getAtk()<1||card.getHp()==null||card.getHp()<1||card.getHp()>11))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Le carte Base devono avere ATK almeno 1 e HP da 1 a 11");
 }
 private void allowedTable(String table){if(immutableTables.contains(table))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Regola o registro operativo non modificabile dal backoffice");}
 @Transactional
 public Map<String,Object> create(String table,Map<String,Object> changes,Integer operator){
   allowedTable(table);
   forbidPasswords(changes);
   requireNewReferences(operator,changes);
   if(Set.of("users","cards").contains(table))throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Creazione riservata ai servizi applicativi");
   Class<?> type=entity(table);
   Object bean;
   try{
     Constructor<?> ctor=type.getDeclaredConstructor();ctor.setAccessible(true);bean=ctor.newInstance();
   }catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
       "Impossibile creare la riga: costruttore non disponibile");}
   assign(bean,changes,true);
   requireEntityScope(operator,bean);
   validateCatalog(bean);
   em.persist(bean);em.flush();
   String recordId=String.valueOf(value(bean,idField(type)));
   auditTrail.record(operator,"CREATE",table,recordId,Map.of(),row(bean));
   return row(bean);
 }
 @Transactional
 public Map<String,Object> update(String table,String rawId,Map<String,Object> changes,Integer operator){
   allowedTable(table);
   forbidPasswords(changes);
   Class<?> type=entity(table);
   Object bean=em.find(type,id(rawId,idField(type).getType()));
   if(bean==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Riga non trovata");
   if(bean instanceof UserAccount)em.refresh(bean,LockModeType.PESSIMISTIC_WRITE);
   requireEntityScope(operator,bean);
   requireNewReferences(operator,changes);
   if(bean instanceof UserAccount user){
     if(user.isDeleted())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Account eliminato: dati storici non modificabili");
     Integer resultingRoleId=null;
     if(changes.containsKey("roleId")){
       try{resultingRoleId=Integer.valueOf(String.valueOf(changes.get("roleId")));}
       catch(NumberFormatException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Ruolo non valido");}
     }
     requireUserPermission(operator,user,resultingRoleId);
   }
   Map<String,Object> previous=row(bean);
   Map<String,Object> remaining=new LinkedHashMap<>(changes);
   if(bean instanceof UserAccount user){
     String nickname=remaining.containsKey("username")?Objects.toString(remaining.remove("username"),""):null;
     String email=remaining.containsKey("email")?Objects.toString(remaining.remove("email"),""):null;
     if(nickname!=null||email!=null)accounts.profile(user,null,null,nickname,email);
     if(remaining.containsKey("active")){
       Object raw=remaining.remove("active");
       if(raw==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Stato account non valido");
       Boolean activeValue=(Boolean)converted(raw,Boolean.class);
       if(activeValue==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Stato account non valido");
       boolean active=activeValue;
       if(active!=user.isActive()){
         if(active){user.setActive(true);user.setDeactivatedAt(null);}
         else accounts.deactivate(user);
       }
     }
     user.setUpdatedAt(Instant.now());
   }
   assign(bean,remaining,false);
   validateCatalog(bean);
   em.flush();
   Map<String,Object> current=row(bean);
   auditTrail.record(operator,"UPDATE",table,rawId,previous,current);
   return current;
 }
 @Transactional
 public void delete(String table,String rawId,Integer operator){
   allowedTable(table);
   if("cards".equals(table))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Il catalogo non può essere eliminato dal CRUD generico");
   Class<?> type=entity(table);
   Object bean=em.find(type,id(rawId,idField(type).getType()));
   if(bean==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Riga non trovata");
   if(bean instanceof UserAccount user){
     requireUserPermission(operator,user,null);
     if(Objects.equals(user.getId(),operator))
       throw new ResponseStatusException(HttpStatus.CONFLICT,
         "Non puoi eliminare il tuo account dal backoffice");
   }
   requireEntityScope(operator,bean);
   Map<String,Object> previous=row(bean);
   if(bean instanceof UserAccount user) {accounts.delete(user);auditTrail.record(operator,"DELETE",table,"erased",Map.of(),Map.of());return;}
   else{em.remove(bean);em.flush();}
   auditTrail.record(operator,"DELETE",table,rawId,previous,Map.of());
 }
}
