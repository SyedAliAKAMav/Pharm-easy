import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Executors;

/** Local educational demo; no identity, real payments, prescriptions or external services. */
public class Main {
    record Product(String id,String name,String category,String description,int price,int stock) {}
    record Line(String id,int qty,int price) {}
    record Order(int id,String status,int total,String created,List<Line> lines) {}
    static List<Product> seed(){return List.of(
        new Product("p01","Paracetamol","Pain relief","Illustrative tablet carton",249,24),
        new Product("p02","Ibuprofen","Pain relief","Illustrative tablet carton",329,18),
        new Product("p03","Vitamin C","Vitamins","Illustrative supplement bottle",499,16),
        new Product("p04","Saline nasal spray","Everyday care","Illustrative spray bottle",389,14),
        new Product("p05","Antiseptic wipes","First aid","Illustrative wipe carton",299,20),
        new Product("p06","Digital thermometer","First aid","Illustrative device package",799,12),
        new Product("p07","Oral rehydration salts","Everyday care","Illustrative sachet carton",459,15),
        new Product("p08","Vitamin D","Vitamins","Illustrative supplement bottle",549,18));}
    static class Bad extends RuntimeException { Bad(String s){super(s);} }
    interface Store { List<Product> products() throws SQLException; List<Order> orders() throws SQLException; Order create(Map<String,Integer> items) throws SQLException; void status(int id,String status) throws SQLException; }
    static List<Line> validate(List<Product> products,Map<String,Integer> items){
        if(items.isEmpty()||items.size()>8)throw new Bad("Choose at least one product.");
        List<Line> lines=new ArrayList<>();
        for(var e:items.entrySet()) { Product p=products.stream().filter(v->v.id.equals(e.getKey())).findFirst().orElseThrow(()->new Bad("Unknown product."));int n=e.getValue();if(n<1||n>10||n>p.stock)throw new Bad("Quantity unavailable.");lines.add(new Line(p.id,n,p.price)); }
        return lines;
    }
    static int total(List<Line> lines){return lines.stream().mapToInt(l->l.qty*l.price).sum();}
    static boolean allowed(String from,String to){return switch(from){case "Pending"->Set.of("Accepted","Declined").contains(to);case "Accepted"->to.equals("Ready");case "Ready"->to.equals("Collected");default->false;};}
    static class Memory implements Store {
        final List<Product> catalog=new ArrayList<>(seed());final List<Order> orders=new ArrayList<>();
        public synchronized List<Product> products(){return List.copyOf(catalog);} public synchronized List<Order> orders(){return List.copyOf(orders);}
        void stock(String id,int delta){for(int i=0;i<catalog.size();i++){Product p=catalog.get(i);if(p.id.equals(id))catalog.set(i,new Product(p.id,p.name,p.category,p.description,p.price,p.stock+delta));}}
        public synchronized Order create(Map<String,Integer> items){var lines=validate(catalog,items);for(Line l:lines)stock(l.id,-l.qty);Order o=new Order(orders.size()+1,"Pending",total(lines),Instant.now().toString(),lines);orders.add(o);return o;}
        public synchronized void status(int id,String status){if(id<1||id>orders.size())throw new Bad("Unknown order.");Order o=orders.get(id-1);if(!allowed(o.status,status))throw new Bad("Invalid status transition.");if(status.equals("Declined"))for(Line l:o.lines)stock(l.id,l.qty);orders.set(id-1,new Order(id,status,o.total,o.created,o.lines));}
    }
    static class Sqlite implements Store {
        final Connection db;
        Sqlite() throws Exception {db=DriverManager.getConnection("jdbc:sqlite:pharm-easy.db");try(Statement s=db.createStatement()){for(String sql:Files.readString(Path.of("schema.sql")).split(";"))if(!sql.isBlank())s.execute(sql);}
            try(PreparedStatement s=db.prepareStatement("INSERT OR IGNORE INTO products VALUES(?,?,?,?,?,?)")){for(Product p:seed()){s.setString(1,p.id);s.setString(2,p.name);s.setString(3,p.category);s.setString(4,p.description);s.setInt(5,p.price);s.setInt(6,p.stock);s.executeUpdate();}}}
        public synchronized List<Product> products() throws SQLException {List<Product> out=new ArrayList<>();try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM products ORDER BY id")){while(r.next())out.add(new Product(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getInt(5),r.getInt(6)));}return out;}
        List<Line> lines(int id)throws SQLException{var out=new ArrayList<Line>();try(var s=db.prepareStatement("SELECT product_id,quantity,unit_price_pence FROM order_items WHERE order_id=? ORDER BY product_id")){s.setInt(1,id);try(var r=s.executeQuery()){while(r.next())out.add(new Line(r.getString(1),r.getInt(2),r.getInt(3)));}}return out;}
        public synchronized List<Order> orders()throws SQLException{var out=new ArrayList<Order>();try(var s=db.createStatement();var r=s.executeQuery("SELECT * FROM orders ORDER BY id")){while(r.next())out.add(new Order(r.getInt(1),r.getString(2),r.getInt(3),r.getString(4),lines(r.getInt(1))));}return out;}
        void stock(Line l,int delta)throws SQLException{try(var s=db.prepareStatement("UPDATE products SET stock=stock+? WHERE id=? AND stock+?>=0")){s.setInt(1,delta);s.setString(2,l.id);s.setInt(3,delta);if(s.executeUpdate()!=1)throw new Bad("Quantity unavailable.");}}
        public synchronized Order create(Map<String,Integer> items)throws SQLException{db.setAutoCommit(false);try{var lines=validate(products(),items);int amount=total(lines);String time=Instant.now().toString();int id;try(var s=db.prepareStatement("INSERT INTO orders(status,total_pence,created_at) VALUES('Pending',?,?)")){s.setInt(1,amount);s.setString(2,time);s.executeUpdate();}try(var s=db.createStatement();var r=s.executeQuery("SELECT last_insert_rowid()")){r.next();id=r.getInt(1);}try(var s=db.prepareStatement("INSERT INTO order_items VALUES(?,?,?,?)")){for(Line l:lines){stock(l,-l.qty);s.setInt(1,id);s.setString(2,l.id);s.setInt(3,l.qty);s.setInt(4,l.price);s.executeUpdate();}}db.commit();return new Order(id,"Pending",amount,time,lines);}catch(SQLException|RuntimeException e){db.rollback();throw e;}finally{db.setAutoCommit(true);}}
        public synchronized void status(int id,String status)throws SQLException{db.setAutoCommit(false);try{Order o=orders().stream().filter(v->v.id==id).findFirst().orElseThrow(()->new Bad("Unknown order."));if(!allowed(o.status,status))throw new Bad("Invalid status transition.");if(status.equals("Declined"))for(Line l:o.lines)stock(l,l.qty);try(var s=db.prepareStatement("UPDATE orders SET status=? WHERE id=?")){s.setString(1,status);s.setInt(2,id);s.executeUpdate();}db.commit();}catch(SQLException|RuntimeException e){db.rollback();throw e;}finally{db.setAutoCommit(true);}}
    }
    static String q(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r")+"\"";}
    static String products(List<Product> ps){return "["+String.join(",",ps.stream().map(p->"{\"id\":"+q(p.id)+",\"name\":"+q(p.name)+",\"category\":"+q(p.category)+",\"description\":"+q(p.description)+",\"price\":"+p.price+",\"stock\":"+p.stock+"}").toList())+"]";}
    static String order(Order o){return "{\"id\":"+o.id+",\"status\":"+q(o.status)+",\"total\":"+o.total+",\"created\":"+q(o.created)+",\"lines\":["+String.join(",",o.lines.stream().map(l->"{\"id\":"+q(l.id)+",\"qty\":"+l.qty+",\"price\":"+l.price+"}").toList())+"]}";}
    static Map<String,String> form(HttpExchange ex)throws IOException{if(!"application/x-www-form-urlencoded".equalsIgnoreCase(ex.getRequestHeaders().getFirst("Content-Type")))throw new Bad("Invalid content type.");byte[] b=ex.getRequestBody().readNBytes(2049);if(b.length>2048)throw new Bad("Request too large.");Map<String,String> out=new LinkedHashMap<>();for(String pair:new String(b,StandardCharsets.UTF_8).split("&")){String[] kv=pair.split("=",2);if(kv.length!=2)throw new Bad("Invalid request.");String k=URLDecoder.decode(kv[0],StandardCharsets.UTF_8),v=URLDecoder.decode(kv[1],StandardCharsets.UTF_8);if(out.putIfAbsent(k,v)!=null)throw new Bad("Duplicate field.");}return out;}
    static void send(HttpExchange e,int code,String type,byte[] b)throws IOException{e.getResponseHeaders().set("Content-Type",type);e.getResponseHeaders().set("Cache-Control","no-store");e.getResponseHeaders().set("X-Content-Type-Options","nosniff");e.getResponseHeaders().set("Content-Security-Policy","default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");e.sendResponseHeaders(code,b.length);try(var out=e.getResponseBody()){out.write(b);}}
    static void json(HttpExchange e,int code,String s)throws IOException{send(e,code,"application/json; charset=utf-8",s.getBytes(StandardCharsets.UTF_8));}
    static void handle(HttpExchange e,Store store)throws IOException{try{String p=e.getRequestURI().getPath(),m=e.getRequestMethod();String host=e.getRequestHeaders().getFirst("Host");if(host==null||!host.matches("(?:localhost|127\\.0\\.0\\.1)(?::[0-9]{1,5})?")){json(e,403,"{\"error\":\"Local demo only\"}");return;}if(m.equals("POST")){String origin=e.getRequestHeaders().getFirst("Origin");if(!("http://"+host).equals(origin)&&origin!=null){json(e,403,"{\"error\":\"Cross-origin request rejected\"}");return;}if(!"1".equals(e.getRequestHeaders().getFirst("X-Demo-Request"))){json(e,403,"{\"error\":\"Missing demo request header\"}");return;}}
        if(p.equals("/api/products")&&m.equals("GET"))json(e,200,products(store.products()));
        else if(p.equals("/api/orders")&&m.equals("GET"))json(e,200,"["+String.join(",",store.orders().stream().map(Main::order).toList())+"]");
        else if(p.equals("/api/orders")&&m.equals("POST")){Map<String,Integer> items=new LinkedHashMap<>();form(e).forEach((k,v)->items.put(k,Integer.parseInt(v)));json(e,201,order(store.create(items)));}
        else if(p.matches("/api/orders/[0-9]+/status")&&m.equals("POST")){store.status(Integer.parseInt(p.split("/")[3]),form(e).getOrDefault("status",""));json(e,200,"{\"ok\":true}");}
        else if(m.equals("GET")&&(p.equals("/")||p.equals("/styles.css")||p.equals("/app.js")||p.matches("/assets/p0[1-8]\\.svg"))){String file=p.equals("/")?"index.html":p.substring(1);String type=file.endsWith(".svg")?"image/svg+xml":file.endsWith(".css")?"text/css":file.endsWith(".js")?"text/javascript":"text/html";send(e,200,type+"; charset=utf-8",Files.readAllBytes(Path.of("web",file)));}
        else json(e,404,"{\"error\":\"Not found\"}");
    }catch(Bad|IllegalArgumentException e1){json(e,400,"{\"error\":"+q(e1 instanceof Bad?e1.getMessage():"Invalid request.")+"}");}catch(SQLException e1){json(e,500,"{\"error\":\"Database operation failed\"}");}finally{e.close();}}
    public static void main(String[] args)throws Exception{boolean memory=Arrays.asList(args).contains("--memory");Store store=memory?new Memory():new Sqlite();HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",18765),32);server.createContext("/",e->handle(e,store));server.setExecutor(Executors.newFixedThreadPool(4));server.start();System.out.println("Pharm-Easy demo: http://127.0.0.1:18765 | "+(memory?"in-memory":"SQLite"));}
}
