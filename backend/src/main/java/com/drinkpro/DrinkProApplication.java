package com.drinkpro;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
public class DrinkProApplication {
 public static void main(String[] args) { SpringApplication.run(DrinkProApplication.class,args); }
 @Bean PasswordEncoder passwordEncoder(){ return new BCryptPasswordEncoder(); }
 @Bean CommandLineRunner bootstrapAdmin(JdbcTemplate db, PasswordEncoder encoder){ return args -> {
   String email=System.getenv("ADMIN_EMAIL"), password=System.getenv("ADMIN_PASSWORD");
   if(email!=null && !email.isBlank() && password!=null && !password.isBlank()) {
     Integer n=db.queryForObject("select count(*) from users where email=?",Integer.class,email.toLowerCase());
     if(n==0) db.update("insert into users(full_name,email,password_hash,role) values(?,?,?,'ADMIN')",System.getenv().getOrDefault("ADMIN_NAME","DrinkPro Administrator"),email.toLowerCase(),encoder.encode(password));
   }
 }; }
}

@RestController
@RequestMapping("/api")
@CrossOrigin
class DrinkProApi {
 private final JdbcTemplate db; private final PasswordEncoder encoder;
 private final Map<String,Session> sessions=new ConcurrentHashMap<>();
 DrinkProApi(JdbcTemplate db,PasswordEncoder encoder){this.db=db;this.encoder=encoder;}
 record Session(UUID id,String name,String role,String branchId){}
 record Login(String email,String password){}
 record Register(String fullName,String email,String phone,String password){}
 record OrderLine(UUID drinkId,Integer quantity){}
 record NewOrder(UUID branchId,List<OrderLine> items){}
 record ApiUser(String token,String role,String fullName){}
 @PostMapping("/auth/register") @ResponseStatus(HttpStatus.CREATED)
 Map<String,Object> register(@RequestBody Register r){
   if(r.fullName()==null||r.fullName().isBlank()||r.email()==null||!r.email().contains("@")||r.password()==null||r.password().length()<8) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Name, valid email and password of at least 8 characters are required");
   if(!db.queryForList("select id from users where email=?",r.email().toLowerCase()).isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Email already registered");
   UUID id=UUID.randomUUID(); db.update("insert into users(id,full_name,email,phone,password_hash,role) values(?,?,?,?,?,'CUSTOMER')",id,r.fullName().trim(),r.email().toLowerCase(),r.phone(),encoder.encode(r.password()));
   return Map.of("id",id,"fullName",r.fullName(),"email",r.email().toLowerCase());
 }
 @PostMapping("/auth/login") ApiUser login(@RequestBody Login r){
   List<Map<String,Object>> rows=db.queryForList("select id,full_name,password_hash,role,branch_id,account_status from users where email=?",r.email()==null?"":r.email().toLowerCase());
   if(rows.isEmpty()||!"ACTIVE".equals(rows.get(0).get("account_status"))||!encoder.matches(r.password()==null?"":r.password(),(String)rows.get(0).get("password_hash"))) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid email or password");
   var u=rows.get(0); String token=UUID.randomUUID().toString(); sessions.put(token,new Session((UUID)u.get("id"),(String)u.get("full_name"),(String)u.get("role"),Objects.toString(u.get("branch_id"),null)));
   return new ApiUser(token,(String)u.get("role"),(String)u.get("full_name"));
 }
 private Session current(String auth){ if(auth==null||!auth.startsWith("Bearer ")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Sign in required"); Session s=sessions.get(auth.substring(7)); if(s==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Session expired; sign in again"); return s; }
 private void admin(Session s){if(!s.role.equals("ADMIN"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Administrator access required");}
 @GetMapping("/branches") List<Map<String,Object>> branches(){ return db.queryForList("select id,branch_name as name,branch_code as code,location,branch_type as type from branches order by branch_name"); }
 @GetMapping("/drinks") List<Map<String,Object>> drinks(@RequestParam UUID branchId){return db.queryForList("select d.id,d.drink_name as name,d.description,d.category,d.unit_price as price,d.image_url as imageUrl,i.quantity_available as available from drinks d join branch_inventory i on i.drink_id=d.id where i.branch_id=? and d.active_status=true and i.quantity_available>0 order by d.drink_name",branchId);}
 @PostMapping("/orders") @ResponseStatus(HttpStatus.CREATED) @Transactional
 Map<String,Object> placeOrder(@RequestHeader(value="Authorization",required=false) String auth,@RequestBody NewOrder req){
   Session u=current(auth); if(!u.role.equals("CUSTOMER"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Customer account required");
   if(req.branchId()==null||req.items()==null||req.items().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select a branch and at least one drink");
   UUID orderId=UUID.randomUUID(); String orderNo="DP-"+OffsetDateTime.now().toEpochSecond()+"-"+UUID.randomUUID().toString().substring(0,5).toUpperCase(); BigDecimal total=BigDecimal.ZERO;
   db.update("insert into orders(id,order_number,customer_id,branch_id,total_amount,order_status,payment_method,payment_status) values(?,?,?,?,0,'CONFIRMED','SIMULATED','PENDING')",orderId,orderNo,u.id,req.branchId());
   for(OrderLine line:req.items()){
     if(line.drinkId()==null||line.quantity()==null||line.quantity()<1||line.quantity()>500)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid item quantity");
     List<BigDecimal> prices=db.query("select d.unit_price from drinks d join branch_inventory i on i.drink_id=d.id where d.id=? and i.branch_id=? and d.active_status=true for update of i",(rs,n)->rs.getBigDecimal(1),line.drinkId(),req.branchId());
     if(prices.isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Drink is not available at the selected branch");
     int changed=db.update("update branch_inventory set quantity_available=quantity_available-?,updated_at=now() where branch_id=? and drink_id=? and quantity_available>=?",line.quantity(),req.branchId(),line.drinkId(),line.quantity());
     if(changed==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient stock for one or more drinks");
     BigDecimal price=prices.get(0), sub=price.multiply(BigDecimal.valueOf(line.quantity())); total=total.add(sub);
     db.update("insert into order_items(order_id,drink_id,quantity,unit_price,subtotal) values(?,?,?,?,?)",orderId,line.drinkId(),line.quantity(),price,sub);
     db.update("insert into inventory_transactions(branch_id,drink_id,transaction_type,quantity_changed,reference_id,description) values(?,?,'SALE',?,?,?)",req.branchId(),line.drinkId(),-line.quantity(),orderId,"Customer order "+orderNo);
     Integer remaining=db.queryForObject("select quantity_available from branch_inventory where branch_id=? and drink_id=?",Integer.class,req.branchId(),line.drinkId());
     Integer min=db.queryForObject("select minimum_stock_level from branch_inventory where branch_id=? and drink_id=?",Integer.class,req.branchId(),line.drinkId());
     if(remaining<=min) db.update("insert into notifications(branch_id,notification_type,message) values(?,'LOW_STOCK',?)",req.branchId(),"Low stock alert: drink "+line.drinkId()+" has "+remaining+" units remaining.");
   }
   db.update("update orders set total_amount=? where id=?",total,orderId);
   return Map.of("id",orderId,"orderNumber",orderNo,"totalAmount",total,"orderStatus","CONFIRMED","paymentStatus","PENDING");
 }
 @GetMapping("/orders/mine") List<Map<String,Object>> myOrders(@RequestHeader(value="Authorization",required=false) String auth){Session u=current(auth);return db.queryForList("select o.id,o.order_number as orderNumber,b.branch_name as branch,o.total_amount as totalAmount,o.order_status as orderStatus,o.payment_status as paymentStatus,o.order_date as orderDate from orders o join branches b on b.id=o.branch_id where o.customer_id=? order by o.order_date desc",u.id);}
 @GetMapping("/admin/dashboard") Map<String,Object> dashboard(@RequestHeader(value="Authorization",required=false) String auth){admin(current(auth)); return Map.of("sales",db.queryForObject("select coalesce(sum(total_amount),0) from orders where order_status not in ('CANCELLED')",BigDecimal.class),"orders",db.queryForObject("select count(*) from orders",Long.class),"customers",db.queryForObject("select count(*) from users where role='CUSTOMER'",Long.class),"drinks",db.queryForObject("select count(*) from drinks where active_status=true",Long.class),"branchSales",db.queryForList("select b.branch_name as branch,coalesce(sum(o.total_amount),0) as sales,count(o.id) as orders from branches b left join orders o on o.branch_id=b.id and o.order_status<>'CANCELLED' group by b.id,b.branch_name order by b.branch_name"));}
 @GetMapping("/admin/orders") List<Map<String,Object>> allOrders(@RequestHeader(value="Authorization",required=false) String auth){admin(current(auth));return db.queryForList("select o.order_number as orderNumber,u.full_name as customer,b.branch_name as branch,o.order_date as orderDate,o.total_amount as totalAmount,o.payment_status as paymentStatus,o.order_status as orderStatus from orders o join users u on u.id=o.customer_id join branches b on b.id=o.branch_id order by o.order_date desc");}
 @GetMapping("/admin/inventory") List<Map<String,Object>> inventory(@RequestHeader(value="Authorization",required=false) String auth){admin(current(auth));return db.queryForList("select b.branch_name as branch,d.drink_name as drink,i.quantity_available as quantity,i.minimum_stock_level as minimum from branch_inventory i join branches b on b.id=i.branch_id join drinks d on d.id=i.drink_id order by b.branch_name,d.drink_name");}
}
