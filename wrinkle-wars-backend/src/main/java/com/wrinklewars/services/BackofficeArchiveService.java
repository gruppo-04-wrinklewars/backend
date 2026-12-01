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
 private final Set<String> privateNames=Set.of("passwordHash","avatarData","avatarType","avatarUpdatedAt","staffSetupRequired","gameInitialized","bootstrapIdentity","erasedOpponentSlotKey");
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
  return result;
 }
 @Transactional(readOnly=true)
 public Map<String,Object> list(String table,int page,int size,Integer operator){Class<?> clazz=entity(table);
  if(tables().stream().noneMatch(t->table.equals(t.get("name"))))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Archivio non disponibile");
  int current=BackofficeQueryService.page(page,size,org.springframework.data.domain.Sort.unsorted()).getPageNumber();
  String name=em.getMetamodel().entity(clazz).getName();
  String where=clazz==StaticPage.class?" where (e.slug like 'faq-%' or e.slug like 'annuncio-%')":"";
  var rows=em.createQuery("select e from "+name+" e"+where+" order by e."+idField(clazz).getName()+" desc",clazz)
    .setFirstResult(current*size).setMaxResults(size).getResultList().stream().map(bean->{
       Map<String,Object> result=row(bean);
       result.put("__canManage",mayManageEntity(operator,bean));
       if(bean instanceof ElderCard c) enrichCard(result,c.getCardId());
       if(bean instanceof ConsumableCard c) enrichCard(result,c.getCardId());
       if(bean instanceof UserAccount u){ result.put("role",em.find(Role.class,u.getRoleId()).getName()); result.put("__canManage",!u.isDeleted()&&operatorRank(operator)>rank(u.getRoleId())&&!Objects.equals(operator,u.getId())); boolean canGrant=!u.isDeleted()&&BackofficeManagementService.mayGrantBenefits(operatorRank(operator),rank(u.getRoleId()),Objects.equals(operator,u.getId())); result.put("__canAdjustCredits",canGrant); result.put("__canGift",canGrant&&u.isActive()); }
       return result;
     }).toList();
  Long total=em.createQuery("select count(e) from "+name+" e"+where,Long.class).getSingleResult();
  return Map.of("items",rows,"total",total,"page",current,"size",size,"totalPages",(total+size-1)/size);
 }
 private void enrichCard(Map<String,Object> row,Integer id){CardCatalog c=em.find(CardCatalog.class,id);if(c!=null){row.put("name",c.getName());row.put("imageUrl",c.getImageUrl());row.put("description",c.getDescription());}}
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
 @Transactional
 public Map<String,Object> create(String table,Map<String,Object> changes,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
 @Transactional
 public Map<String,Object> update(String table,String rawId,Map<String,Object> changes,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
 @Transactional
 public void delete(String table,String rawId,Integer operator){throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Usa le operazioni amministrative dedicate");}
}
