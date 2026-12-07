package com.wrinklewars.services;
import com.wrinklewars.entities.*;
import jakarta.persistence.*;
import jakarta.persistence.metamodel.EntityType;
import java.lang.reflect.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Read-only JPA archive. Administrative writes are handled by dedicated services. */
@Service public class BackofficeArchiveService {
 private final EntityManager em;
 public BackofficeArchiveService(EntityManager em,AuditTrailService auditTrail,AccountService accounts){
  this.em=em;
 }
 private static final Set<String> USER_REFERENCES=Set.of(
    "userId","operatorId","authorId","senderId","recipientId",
    "challengerId","opponentId","winnerId","previousOwnerId","newOwnerId");
 private static final Set<String> INDIRECT_REFERENCES=Set.of(
    "deckId","cardInstanceId","purchaseId","tradeId","challengeId","ticketId");
 private final Set<String> privateNames=Set.of("authEpoch","passwordHash","passwordResetTokenHash","passwordResetExpiresAt","avatarData","avatarType","avatarUpdatedAt","staffSetupRequired","gameInitialized","bootstrapIdentity","erasedOpponentSlotKey");
 private final Set<String> immutableTables=Set.of("users","cards","static_pages","backoffice_audit_logs","privacy_acceptances","consent_history","roles",
     "factions","faction_advantages","rarities","game_modes","card_types","consumable_categories",
     "card_packs","elder_pack_contents","consumable_pack_contents","transaction_types","consumable_cards",
     "challenges","active_battles","challenge_card_snapshots","trades","offered_trade_cards",
     "accepted_trade_cards","requested_trade_cards","card_transfer_history","credit_transactions",
     "card_instances","decks","deck_compositions","pack_purchases","pack_purchase_cards",
     "elder_cards","cookie_preferences","ticket_replies","note_types","support_messages");
 private static final Set<String> PROTECTED_USER_FIELDS=Set.of("creditBalance","name","surname","email","username","roleId","active","dailyStreak","lastLoginAt","createdAt","updatedAt");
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
    .filter(t->Set.of("users","elder_cards","consumable_cards","cards","card_packs","credit_transactions","challenges","trades","roles","rarities","factions","consumable_categories","note_types","game_modes","static_pages").contains(t.getAnnotation(Table.class).name()))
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
  if(obj instanceof CardCatalog c)result.put("imageUrl",CatalogImageService.cardUrl(em,c.getId()));
  if(obj instanceof CardPack p)result.put("imageUrl",CatalogImageService.packUrl(em,p.getId()));
  return result;
 }
 private record Filter(String where,Map<String,Object> values) {}
 private Filter filter(Class<?> clazz,Map<String,String> input) {
   List<String> conditions=new ArrayList<>(); Map<String,Object> values=new LinkedHashMap<>();
   if(clazz==StaticPage.class) conditions.add("(e.slug like 'faq-%' or e.slug like 'annuncio-%')");
   Set<String> allowed=clazz==UserAccount.class?Set.of("id","nickname","role","state"):
       clazz==ElderCard.class?Set.of("id","name","rarityId","factionId","state"):
       clazz==ConsumableCard.class?Set.of("id","name","state"):
       clazz==CardCatalog.class?Set.of("id","name"):
       clazz==CreditTransaction.class?Set.of("id","userId"):Set.of();
   for(var entry:input.entrySet()) {
     String k=entry.getKey(), v=entry.getValue();
     if(!allowed.contains(k))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtro non supportato: "+k);
     if(v==null||v.isBlank())continue; v=v.strip();
     if(v.length()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Filtro troppo lungo");
     switch(k) {
       case "id","rarityId","factionId","userId" -> {try { long n=Long.parseLong(v); if(n<=0)throw new NumberFormatException();
           Object typed; if(k.equals("id")&&idField(clazz).getType()==Long.class)typed=Long.valueOf(n);else typed=Integer.valueOf(Math.toIntExact(n));
           values.put(k,typed); conditions.add("e."+k+" = :"+k);
         }catch(ArithmeticException|NumberFormatException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"ID filtro non valido");}}
       case "nickname" -> {values.put(k,v.toLowerCase(Locale.ROOT));conditions.add("locate(:nickname,lower(e.username)) > 0");}
       case "name" -> {values.put(k,v.toLowerCase(Locale.ROOT));conditions.add(clazz==CardCatalog.class?"locate(:name,lower(e.name)) > 0":"exists (select c.id from CardCatalog c where c.id = e.cardId and locate(:name,lower(c.name)) > 0)");}
       case "role" -> {v=v.toUpperCase(Locale.ROOT);if(!Set.of("OWNER","ADMIN","DEVELOPER","USER").contains(v))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Ruolo non valido");values.put(k,v);conditions.add("exists (select r.id from Role r where r.id = e.roleId and r.name = :role)");}
       case "state" -> {if(!Set.of("active","inactive","deleted").contains(v)||("deleted".equals(v)&&clazz!=UserAccount.class))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Stato non valido");conditions.add(clazz==UserAccount.class?("deleted".equals(v)?"e.deletedAt is not null":"e.deletedAt is null and e.active = "+"active".equals(v)):"e.active = "+"active".equals(v));}
     }
   }
   return new Filter(conditions.isEmpty()?"":" where "+String.join(" and ",conditions),values);
 }
 private <T> TypedQuery<T> bind(TypedQuery<T> query,Filter f){f.values().forEach(query::setParameter);return query;}
 private Class<?> readable(String table){Class<?> clazz=entity(table);if(tables().stream().noneMatch(t->table.equals(t.get("name"))))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Archivio non disponibile");return clazz;}
 @Transactional(readOnly=true)
 public Map<String,Object> list(String table,int page,int size,Integer operator){return list(table,page,size,operator,Map.of());}
 @Transactional(readOnly=true)
 public Map<String,Object> list(String table,int page,int size,Integer operator,Map<String,String> filters){Class<?> clazz=readable(table);
  int current=BackofficeQueryService.page(page,size,org.springframework.data.domain.Sort.unsorted()).getPageNumber();
  String name=em.getMetamodel().entity(clazz).getName(); Filter f=filter(clazz,filters);
  var rows=bind(em.createQuery("select e from "+name+" e"+f.where()+" order by e."+idField(clazz).getName()+" desc",clazz),f)
    .setFirstResult(current*size).setMaxResults(size).getResultList().stream().map(bean->displayRow(bean,operator)).toList();
  Long total=bind(em.createQuery("select count(e) from "+name+" e"+f.where(),Long.class),f).getSingleResult();
  return Map.of("items",rows,"total",total,"page",current,"size",size,"totalPages",(total+size-1)/size);
 }
 private Map<String,Object> displayRow(Object bean,Integer operator){
       Map<String,Object> result=row(bean);
       result.put("__canManage",mayManageEntity(operator,bean));
       if(bean instanceof ElderCard c) enrichCard(result,c.getCardId());
       if(bean instanceof ConsumableCard c) enrichCard(result,c.getCardId());
       if(bean instanceof UserAccount u){ result.put("role",em.find(Role.class,u.getRoleId()).getName()); result.put("__canManage",!u.isDeleted()&&operatorRank(operator)>rank(u.getRoleId())&&!Objects.equals(operator,u.getId())); boolean canGrant=!u.isDeleted()&&BackofficeManagementService.mayGrantBenefits(operatorRank(operator),rank(u.getRoleId()),Objects.equals(operator,u.getId())); result.put("__canAdjustCredits",canGrant); result.put("__canGift",canGrant&&u.isActive()); }
       if(bean instanceof StaticPage p&&p.getSlug().startsWith("annuncio-"))result.put("publicationStatus",PublicationWindow.status(p.getPublishAt(),p.getExpireAt(),Instant.now()));
       return result;
 }
 private static final Map<String,List<String>> CSV_COLUMNS=Map.of(
    "users",List.of("id","username","role","active","creditBalance","createdAt"),
    "elder_cards",List.of("id","cardId","name","rarityId","factionId","atk","hp","weight","active"),
    "consumable_cards",List.of("id","cardId","name","consumableCategoryId","effectCode","active"),
    "cards",List.of("id","name","nickname","cardTypeId"),
    "credit_transactions",List.of("id","userId","transactionTypeId","amount","createdAt"));
 /**
  * Builds export data using the same scoped access restrictions as archive reads.
  */
 @Transactional(readOnly=true)
 public String export(String table,Integer operator,Map<String,String> filters){
   List<String> columns=CSV_COLUMNS.get(table); if(columns==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Esportazione non supportata");
   Class<?> clazz=readable(table); Filter f=filter(clazz,filters); String name=em.getMetamodel().entity(clazz).getName();
   // CSV is stricter than on-screen archive: never export another peer/higher account or its transactions.
   if(clazz==UserAccount.class||clazz==CreditTransaction.class){
      int actor=operatorRank(operator); if(actor<1)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Backoffice riservato");
      var roles=em.createQuery("select r from Role r",Role.class).getResultList().stream().filter(r->rank(r.getId())<actor).map(Role::getId).toList();
      String scope=clazz==UserAccount.class?"(e.id = :csvActor or e.roleId in :csvRoles)":"exists (select u.id from UserAccount u where u.id = e.userId and (u.id = :csvActor or u.roleId in :csvRoles))";
      f.values().put("csvActor",operator);f.values().put("csvRoles",roles);f=new Filter(f.where().isEmpty()?" where "+scope:f.where()+" and "+scope,f.values());
   }
   var data=bind(em.createQuery("select e from "+name+" e"+f.where()+" order by e."+idField(clazz).getName()+" desc",clazz),f).setMaxResults(10001).getResultList();
   if(data.size()>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Limite 10000 righe: restringere i filtri");
   StringBuilder csv=new StringBuilder("\uFEFF").append(String.join(",",columns)).append("\r\n");
   for(var bean:data){var r=displayRow(bean,operator);csv.append(String.join(",",columns.stream().map(k->BackofficeQueryService.cell(r.get(k))).toList())).append("\r\n");}
   return csv.toString();
 }
 private void enrichCard(Map<String,Object> row,Integer id){CardCatalog c=em.find(CardCatalog.class,id);if(c!=null){row.put("name",c.getName());row.put("imageUrl",CatalogImageService.cardUrl(em,id));row.put("description",c.getDescription());}}
 /** Hierarchy also applies to ticket ownership. */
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
   if(!BackofficeManagementService.mayManage(actor,rank(target.getRoleId()),Objects.equals(operator,target.getId()),resultingRoleId!=null)||
       (resultingRoleId!=null && actor<=rank(resultingRoleId)))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Non hai il permesso di modificare questo account o assegnare questo ruolo");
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
 /**
  * Checks whether the staff member may access records associated with the relevant accounts.
  */
 public void requireUserScope(Integer operator,Integer userId) {
   if(userId==null)return;
   UserAccount target=em.find(UserAccount.class,userId);
   if(target!=null && operatorRank(operator)<rank(target.getRoleId()))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Non puoi modificare informazioni appartenenti a questo account");
 }
 /**
  * Rejects attempts to edit password-related fields through generic administration.
  */
 void forbidPasswords(Map<String,Object> changes) {
   if(changes.keySet().stream().anyMatch(field ->
      field.toLowerCase(Locale.ROOT).contains("password")))
     throw new ResponseStatusException(HttpStatus.FORBIDDEN,
       "Le password non possono essere create o modificate dal backoffice");
 }
 /**
  * Applies the generic creation policy before persisting a permitted record.
  */
 @Transactional
 public Map<String,Object> create(String table,Map<String,Object> changes,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
 /**
  * Checks field and record permissions before applying a generic update.
  */
 @Transactional
 public Map<String,Object> update(String table,String rawId,Map<String,Object> changes,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
 /**
  * Checks whether a generic deletion is permitted before modifying persistent data.
  */
 @Transactional
 public void delete(String table,String rawId,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
}
