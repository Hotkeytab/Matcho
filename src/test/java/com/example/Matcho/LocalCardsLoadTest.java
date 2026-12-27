package com.example.Matcho;

import com.example.Matcho.User.model.*;
import com.example.Matcho.User.repository.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "server.address=127.0.0.1", "spring.datasource.url=jdbc:h2:mem:cardsload;MODE=MySQL",
    "spring.jpa.hibernate.ddl-auto=create-drop", "matcho.mail.from=test@example.org"})
@EnabledIfEnvironmentVariable(named="MATCHO_LOCAL_LOAD", matches="yes")
class LocalCardsLoadTest {
    @LocalServerPort int port;
    @Autowired jakarta.persistence.EntityManagerFactory emf;
    @Autowired com.zaxxer.hikari.HikariDataSource datasource;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired com.example.Matcho.Auth.Sessions sessions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
    @org.springframework.boot.test.mock.mockito.MockBean org.springframework.mail.javamail.JavaMailSender mail;

    private HttpRequest seed(Role role) {
        var member=new User();
        String name=UUID.randomUUID().toString();
        member.setUsername(name);
        member.setEmail(name+"@example.org");
        member.setPassword("hash");
        member.setRole(role);
        member.setStatus("active");
        member.completeSelfie();
        member.confirmEmail();
        member.setDateOfBirth(LocalDate.of(1995,1,1));
        member.setFirstName("Test");
        member.setLastName("Load");
        member.setGender("other");
        member.setUpdatedAt(LocalDateTime.now());
        member.publishCard(true);
        long id=users.save(member).getId();
        // La liste ne lit que les métadonnées des photos.
        jdbc.update("insert into gallery_photos(id,owner,created,status) values (?,?,?,'APPROVED')",
            UUID.randomUUID().toString(),id,LocalDateTime.now());
        var account=org.springframework.security.core.userdetails.User.withUsername(name)
            .password("hash").roles("USER").build();
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/cards"))
            .timeout(Duration.ofSeconds(3)).header("Authorization","Bearer "+sessions.open(account,"local").jwt()).build();
    }

    @Test @Timeout(180)
    void localCards() throws Exception {
        var role=roles.findByName("USER");
        if (role==null) {
            role=new Role();
            role.setName("USER");
            role.setUpdatedAt(LocalDateTime.now());
            role=roles.save(role);
        }
        var requests=new ArrayList<HttpRequest>();
        boolean large="yes".equals(System.getenv("MATCHO_LARGE_DATASET"));
        int clients=large ? 256 : 80;
        for(int i=0;i<clients;i++) requests.add(seed(role));
        if (large) {
            assertEquals("H2",jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>)
                conn -> conn.getMetaData().getDatabaseProductName()));
            jdbc.update("""
                insert into users(username,email,password,gender,coins,first_name,last_name,date_of_birth,
                    status,email_verified,role_id,updated_at,card_published,selfie_passed_at)
                select 'local-' || x,'local-' || x || '@example.invalid','hash','other',0,'Test','Local',
                    date '1995-01-01','active',true,?,current_timestamp,true,current_timestamp
                from system_range(1,?)
                """,role.getId(),100000-clients);
            jdbc.update("""
                insert into gallery_photos(id,owner,created,status)
                select cast(random_uuid() as varchar),id,current_timestamp,'APPROVED'
                from users where username like 'local-%'
                """);
            assertEquals(100000,jdbc.queryForObject("select count(*) from users where card_published=true",Integer.class));
            assertEquals(100000,jdbc.queryForObject("select count(distinct owner) from gallery_photos where status='APPROVED'",Integer.class));
            System.out.println("LOAD dataset=100000");
        }
        var client=HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .proxy(java.net.ProxySelector.of(null)).connectTimeout(Duration.ofSeconds(2)).build();
        var stats=emf.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        boolean enabled=stats.isStatisticsEnabled();
        var cpu=(com.sun.management.OperatingSystemMXBean)java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        for(int i=0;i<12;i++) {
            if(i==11) { stats.setStatisticsEnabled(true); stats.clear(); }
            var response=client.send(requests.get(i),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,response.statusCode());
            assertEquals(10,mapper.readTree(response.body()).path("items").size());
        }
        System.out.println("METRIC sql="+stats.getPrepareStatementCount()+" pool="+datasource.getMaximumPoolSize());
        stats.setStatisticsEnabled(enabled);
        int[] levels=large ? new int[]{8,32,64,128,256} : new int[]{1,4,8,16,32,64};
        for(int n:levels) {
            var pool=Executors.newFixedThreadPool(n);
            var samples=new ConcurrentLinkedQueue<Long>();
            var errors=new ConcurrentHashMap<String,Integer>();
            var stop=new AtomicBoolean();
            var monitor=Executors.newSingleThreadScheduledExecutor();
            var waiting=new IntSummaryStatistics();
            var active=new IntSummaryStatistics();
            var heap=new LongSummaryStatistics();
            var runtime=Runtime.getRuntime();
            monitor.scheduleAtFixedRate(() -> {
                var poolStats=datasource.getHikariPoolMXBean();
                waiting.accept(poolStats.getThreadsAwaitingConnection());
                active.accept(poolStats.getActiveConnections());
                heap.accept((runtime.totalMemory()-runtime.freeMemory())/1048576);
            },0,100,TimeUnit.MILLISECONDS);
            long cpuStart=cpu.getProcessCpuTime();
            long start=System.nanoTime();
            try {
                var tasks=new ArrayList<Future<?>>();
                for(int i=0;i<n;i++) {
                    int worker=i;
                    tasks.add(pool.submit(() -> {
                        // Répartir le trafic sur les sessions de test sans changer les quotas.
                        int slot=worker;
                        while(!stop.get() && System.nanoTime()-start<(large ? 10_000_000_000L : 4_000_000_000L)) {
                            long t=System.nanoTime();
                            try {
                                var request=requests.get(slot);
                                if (large) slot=(slot+n)%clients;
                                var current=request;
                                if (large) {
                                    int cursor=ThreadLocalRandom.current().nextInt(99900);
                                    current=HttpRequest.newBuilder(request,(key,value)->true)
                                        .uri(URI.create(request.uri()+"?after="+cursor)).build();
                                }
                                var res=client.send(current,HttpResponse.BodyHandlers.ofString());
                                if(res.statusCode()==200 && mapper.readTree(res.body()).path("items").size()==10) {
                                    samples.add(System.nanoTime()-t);
                                    continue;
                                }
                                errors.merge("HTTP"+res.statusCode(),1,Integer::sum);
                            } catch(Exception e) {
                                errors.merge(e.getClass().getSimpleName(),1,Integer::sum);
                            }
                            stop.set(true);
                        }
                    }));
                }
                for(var task:tasks) task.get(15,TimeUnit.SECONDS);
            } finally {
                pool.shutdownNow();
                monitor.shutdownNow();
                monitor.awaitTermination(1,TimeUnit.SECONDS);
            }
            double seconds=(System.nanoTime()-start)/1e9;
            System.out.printf(Locale.ROOT,"METRIC clients=%d cpuCores=%.2f heapPeakMiB=%d active=%.1f waiting=%.1f%n",
                n,(cpu.getProcessCpuTime()-cpuStart)/1e9/seconds,heap.getMax(),active.getAverage(),waiting.getAverage());
            var times=samples.stream().sorted().toList();
            int count=times.size();
            double p95=count==0 ? 0 : times.get((int)Math.ceil(count*.95)-1)/1e6;
            System.out.printf(Locale.ROOT,"LOAD users=%d ok=%d rps=%.1f p50=%.1fms p95=%.1fms errors=%s%n",
                n,count,count/seconds,count==0?0:times.get(count/2)/1e6,p95,errors);
            if (large && !errors.isEmpty()) break;
            assertTrue(errors.isEmpty(),errors.toString());
            if(p95>1500) break;
        }
    }
}
