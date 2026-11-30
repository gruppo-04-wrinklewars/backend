package com.wrinklewars.services;

import com.wrinklewars.entities.*;
import com.wrinklewars.repositories.*;
import jakarta.persistence.*;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Explicit operations only; no generic database writes. */
@Service
public class BackofficeManagementService {
 private final EntityManager em;
 private final AuditTrailService audit;
 private final AccountService accounts;
 private final EconomyService economy;
 private final BackofficeArchiveService archive;
 public BackofficeManagementService(EntityManager em,AuditTrailService audit,AccountService accounts,EconomyService economy,BackofficeArchiveService archive){this.em=em;this.audit=audit;this.accounts=accounts;this.economy=economy;this.archive=archive;}
 private static ResponseStatusException bad(String s){return new ResponseStatusException(HttpStatus.BAD_REQUEST,s);}
 private static ResponseStatusException conflict(String s){return new ResponseStatusException(HttpStatus.CONFLICT,s);}
 private static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN,"Operazione non autorizzata per questo ruolo");}
 private <T> T get(Class<T> c,int id){T x=em.find(c,id);if(x==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Riferimento non trovato: "+id);return x;}
 private <T> List<T> all(Class<T> c){return em.createQuery("select x from "+c.getSimpleName()+" x",c).getResultList();}
 static int rank(String role){return switch(role.toUpperCase(Locale.ROOT)){case "OWNER"->3;case "ADMIN"->2;case "DEVELOPER"->1;default->0;};}
 private int rank(UserAccount user){return rank(get(Role.class,user.getRoleId()).getName());}
 static boolean mayManage(int actor,int target,boolean self,boolean restricted){return !self&&actor>target&&actor>0&&(!restricted||actor>=2);}
 private UserAccount operator(int id){UserAccount u=get(UserAccount.class,id);if(!u.isActive()||u.isDeleted()||u.isStaffSetupRequired()||rank(u)<1)throw forbidden();return u;}
 private UserAccount target(int actor,int id,boolean restricted){UserAccount a=operator(actor);UserAccount u=em.find(UserAccount.class,id,LockModeType.PESSIMISTIC_WRITE);if(u==null||u.isDeleted())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Account non disponibile");if(!mayManage(rank(a),rank(u),actor==id,restricted))throw forbidden();return u;}
 private static void keys(Map<String,Object> m,String... allowed){if(!Set.of(allowed).containsAll(m.keySet()))throw bad("Campi non consentiti");}
 private static String text(Map<String,Object> m,String key,int max,boolean required){Object raw=m.get(key);if(raw==null&&!required)return null;if(!(raw instanceof String))throw bad("Campo non valido: "+key);String s=((String)raw).strip();if(s.isEmpty()){if(required)throw bad("Campo obbligatorio: "+key);return null;}if(s.length()>max)throw bad("Campo troppo lungo: "+key);return s;}
 static int integer(Map<String,Object> m,String key,int min,int max){try{int n=Integer.parseInt(Objects.toString(m.get(key),""));if(n<min||n>max)throw new IllegalArgumentException();return n;}catch(RuntimeException e){throw bad("Valore intero non valido: "+key);}}
 static String image(Map<String,Object> m){String s=text(m,"imageUrl",500,true);try{URI u=URI.create(s);if(!"https".equalsIgnoreCase(u.getScheme())&& !"http".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();return s;}catch(RuntimeException ex){throw bad("URL immagine HTTP/HTTPS assoluto non valido");}}
 private static boolean state(Map<String,Object> m){if(!(m.get("active") instanceof Boolean b))throw bad("Stato booleano obbligatorio");return b;}
 private Map<String,Object> saved(Object o){em.flush();return archive.row(o);}
 private Map<String,Object> accountSnapshot(UserAccount u){return Map.of("roleId",u.getRoleId(),"creditBalance",u.getCreditBalance(),"active",u.isActive());}
 @Transactional public Map<String,Object> role(int actor,int id,Map<String,Object> m){keys(m,"roleId");UserAccount u=target(actor,id,true);if(u.isStaffSetupRequired())throw conflict("Completare la configurazione iniziale prima di cambiare ruolo");Role next=get(Role.class,integer(m,"roleId",1,Integer.MAX_VALUE));if(!Set.of("USER","DEVELOPER","ADMIN").contains(next.getName())||rank(next.getName())>=rank(operator(actor)))throw forbidden();var before=accountSnapshot(u);u.setRoleId(next.getId());u.setUpdatedAt(Instant.now());em.flush();audit.record(actor,"UPDATE","users",String.valueOf(id),before,accountSnapshot(u));return accountSnapshot(u);}
 @Transactional public Map<String,Object> credits(int actor,int id,Map<String,Object> m){keys(m,"amount","reason");UserAccount u=target(actor,id,false);int amount=integer(m,"amount",-Integer.MAX_VALUE,Integer.MAX_VALUE);if(amount==0)throw bad("Importo diverso da zero richiesto");String reason=text(m,"reason",255,true);var before=accountSnapshot(u);economy.recordTransaction(u,amount,"STAFF_ADJUSTMENT",null,null,null,reason);var after=new LinkedHashMap<String,Object>(accountSnapshot(u));after.put("reason",reason);audit.record(actor,"UPDATE","users",String.valueOf(id),before,after);return after;}
 @Transactional public Map<String,Object> accountState(int actor,int id,Map<String,Object> m){keys(m,"active");UserAccount u=target(actor,id,true);boolean active=state(m);var before=accountSnapshot(u);if(u.isActive()!=active){if(active){u.setActive(true);u.setDeactivatedAt(null);}else accounts.deactivate(u);u.setUpdatedAt(Instant.now());}em.flush();audit.record(actor,"UPDATE","users",String.valueOf(id),before,accountSnapshot(u));return accountSnapshot(u);}
 @Transactional public void deleteAccount(int actor,int id){UserAccount u=target(actor,id,true);accounts.delete(u);audit.record(actor,"DELETE","users","erased",Map.of(),Map.of());}
 private GameModeConfiguration base(){return all(GameModeConfiguration.class).stream().filter(x->"BASE".equals(x.getName())).findFirst().orElseThrow();}
 private void catalogLock(){em.lock(base(),LockModeType.PESSIMISTIC_WRITE);}
 private List<ElderCard> activeElders(){return all(ElderCard.class).stream().filter(ElderCard::isActive).toList();}
 private void validateConsumables(){em.flush();var pool=all(ConsumableCard.class).stream().filter(ConsumableCard::isActive).collect(Collectors.groupingBy(ConsumableCard::getConsumableCategoryId,Collectors.counting()));for(ConsumablePackContents q:all(ConsumablePackContents.class))if(pool.getOrDefault(q.getConsumableCategoryId(),0L)<q.getQuantity())throw conflict("Il pacchetto consumabili non avrebbe abbastanza carte attive");}
 private void validatePool(){
  em.flush();List<ElderCard> active=activeElders();Map<Integer,Long> pool=active.stream().collect(Collectors.groupingBy(ElderCard::getRarityId,Collectors.counting()));
  for(ElderPackContents q:all(ElderPackContents.class))if(pool.getOrDefault(q.getRarityId(),0L)<q.getQuantity())throw conflict("Ritiro non consentito: un pacchetto già ottenibile non avrebbe abbastanza carte attive");
  List<ElderCard> starter=active.stream().sorted(Comparator.comparingInt(ElderCard::getWeight).thenComparing(ElderCard::getCardId)).limit(15).toList();
  if(starter.size()!=15||starter.stream().mapToInt(ElderCard::getWeight).sum()>165||starter.stream().collect(Collectors.groupingBy(ElderCard::getFactionId,Collectors.counting())).values().stream().anyMatch(n->n>7))throw conflict("Il mazzo iniziale non sarebbe valido");
  for(var r:starter.stream().collect(Collectors.groupingBy(ElderCard::getRarityId,Collectors.counting())).entrySet()){Short max=get(RarityCatalog.class,r.getKey()).getMaxCardsPerDeck();if(max!=null&&r.getValue()>max)throw conflict("Il mazzo iniziale supererebbe il limite di rarità");}
 }
 @Transactional public Map<String,Object> createCard(int actor,String kind,Map<String,Object> m){operator(actor);catalogLock();boolean elder="elder_cards".equals(kind);if(!elder&&!"consumable_cards".equals(kind))throw bad("Tipo carta non valido");if(elder)keys(m,"name","nickname","description","imageUrl","factionId","rarityId","atk","hp","noteTypeId","note","active");else keys(m,"name","nickname","description","imageUrl","categoryId","effectCode","effectText","noteTypeId","note","active");String name=text(m,"name",100,true);if(all(CardCatalog.class).stream().anyMatch(c->c.getName().equalsIgnoreCase(name)))throw conflict("Nome carta già presente");String img=image(m),desc=text(m,"description",8000,false),nick=text(m,"nickname",150,false),note=text(m,"note",8000,false);Integer noteId=null;if(note!=null)noteId=get(NoteType.class,integer(m,"noteTypeId",1,Integer.MAX_VALUE)).getId();else if(m.get("noteTypeId")!=null&&!Objects.toString(m.get("noteTypeId"),"").isBlank())throw bad("Inserire il testo della nota");
  int type=all(CardType.class).stream().filter(t->t.getName().equals(elder?"ELDER":"CONSUMABLE")).findFirst().orElseThrow().getId();CardCatalog c=new CardCatalog(name,nick,desc,img,type,noteId,note);em.persist(c);em.flush();Object subtype;
  if(elder){int faction=get(FactionCatalog.class,integer(m,"factionId",1,Integer.MAX_VALUE)).getId();RarityCatalog r=get(RarityCatalog.class,integer(m,"rarityId",1,Integer.MAX_VALUE));int atk=integer(m,"atk",r.getAtkMin(),r.getAtkMax()),hp=integer(m,"hp",r.getHpMin(),r.getHpMax());subtype=new ElderCard(c.getId(),faction,r.getId(),(short)atk,(short)hp);}
  else{ConsumableCard x=new ConsumableCard();x.setCardId(c.getId());x.setConsumableCategoryId(get(ConsumableCategory.class,integer(m,"categoryId",1,Integer.MAX_VALUE)).getId());String code=text(m,"effectCode",80,true).toUpperCase(Locale.ROOT);if(!code.matches("[A-Z0-9_]+"))throw bad("Codice effetto: lettere, numeri e underscore");if(all(ConsumableCard.class).stream().anyMatch(v->v.getEffectCode().equalsIgnoreCase(code)))throw conflict("Codice effetto già presente");x.setEffectCode(code);x.setEffectText(text(m,"effectText",8000,true));subtype=x;}
  if(m.containsKey("active")){if(subtype instanceof ElderCard e)e.setActive(state(m));else ((ConsumableCard)subtype).setActive(state(m));}
  em.persist(subtype);em.flush();if(elder)validatePool();else validateConsumables();var result=new LinkedHashMap<>(archive.row(c));result.putAll(archive.row(subtype));audit.record(actor,"CREATE",kind,Objects.toString(result.get("id")),Map.of(),result);return result;
 }
 @Transactional public Map<String,Object> cardEdit(int actor,String kind,int id,Map<String,Object> m){operator(actor);catalogLock();keys(m,"active","imageUrl","description");Object bean;Integer cardId; if("elder_cards".equals(kind)){ElderCard c=get(ElderCard.class,id);bean=c;cardId=c.getCardId();}else if("consumable_cards".equals(kind)){ConsumableCard c=get(ConsumableCard.class,id);bean=c;cardId=c.getCardId();}else throw bad("Tipo carta non valido");CardCatalog c=get(CardCatalog.class,cardId);var before=new LinkedHashMap<>(archive.row(bean));before.put("imageUrl",c.getImageUrl());before.put("description",c.getDescription());if(m.containsKey("active")){boolean active=state(m);if(bean instanceof ElderCard e)e.setActive(active);else ((ConsumableCard)bean).setActive(active);}if(m.containsKey("imageUrl"))c.setImageUrl(image(m));if(m.containsKey("description"))c.setDescription(text(m,"description",8000,false));c.setUpdatedAt(Instant.now());if(bean instanceof ElderCard)validatePool();else validateConsumables();var after=new LinkedHashMap<>(saved(bean));after.put("imageUrl",c.getImageUrl());after.put("description",c.getDescription());audit.record(actor,"UPDATE",kind,String.valueOf(id),before,after);return after;}
}
