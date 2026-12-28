package fr.programmev1.core;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/**
 * Standalone reference model for the developer marketplace.
 * Not connected to the SpaceCraft economy, GS runtime, or a persistent database.
 * All operations are synchronized and balance amounts are integer demo credits.
 */
public final class Market {
    public record VersionKey(String listing, int major, int minor) {
        public VersionKey { Objects.requireNonNull(listing); if(listing.isBlank()||listing.length()>64||major<1||minor<0)throw new IllegalArgumentException("version"); }
    }
    public record Offer(VersionKey key, UUID seller, long price, String hash, Set<String> capabilities, boolean approved) {}
    private record Release(Offer offer, String source) {}
    public enum State { ESCROW, SETTLED, REFUNDED }
    public record Receipt(UUID id, UUID buyer, VersionKey version, long price, State state) {}
    private record License(UUID buyer, String listing, int major, Set<String> permissions) {}
    private record Order(Receipt receipt, Set<String> permissions) {}
    private final Map<UUID,Long> wallet = new HashMap<>();
    private final Map<VersionKey,Release> releases = new HashMap<>();
    private final Map<UUID,Order> orders = new HashMap<>();
    private final Map<String,UUID> owners = new HashMap<>();
    private final Set<License> licenses = new HashSet<>();
    private final Set<String> allowedCaps=Set.of("READ_GRID","READ_STOCK","READ_ENERGY","READ_DIAGNOSTICS","CONTROL_DOORS","WRITE_DISPLAY");
    private long minted, held;
    // In production only trusted economy adapter may invoke this method.
    public synchronized void grantDemoCredits(UUID player,long n) {
        Objects.requireNonNull(player);
        if(n<0||n>1_000_000) throw new IllegalArgumentException("credits");
        long old=balance(player), next=Math.addExact(old,n), total=Math.addExact(minted,n);
        wallet.put(player,next);minted=total;
    }
    public synchronized long balance(UUID player){return wallet.getOrDefault(player,0L);}
    public synchronized long escrow(){return held;}
    public synchronized long totalDemoCredits(){return minted;}
    public synchronized long accountedCredits(){return Math.addExact(held,wallet.values().stream().mapToLong(Long::longValue).sum());}
    public synchronized Offer publish(UUID seller,VersionKey k,long price,String source,Set<String> caps) {
        Objects.requireNonNull(seller);Objects.requireNonNull(source);Objects.requireNonNull(caps);
        if(price<0||price>1_000_000||source.isBlank()||source.length()>8000||!allowedCaps.containsAll(caps))throw new IllegalArgumentException("release");
        if(releases.containsKey(k))throw new IllegalStateException("immutable version");
        UUID owner=owners.get(k.listing);
        if(owner!=null&&!owner.equals(seller))throw new SecurityException("not author");
        Offer offer=new Offer(k,seller,price,sha(source),Set.copyOf(caps),false);
        releases.put(k,new Release(offer,source)); owners.putIfAbsent(k.listing,seller);return offer;
    }
    // Called only by trusted reviewer in a real server implementation; no client-supplied approval.
    public synchronized Offer review(VersionKey key, boolean approved) {
        Release release=require(key);
        Offer o=release.offer;
        Offer next=new Offer(key,o.seller,o.price,o.hash,o.capabilities,approved);
        releases.put(key,new Release(next,release.source));return next;
    }
    public synchronized List<Offer> catalog() {
        return releases.values().stream().map(Release::offer).filter(Offer::approved)
          .sorted(Comparator.comparing((Offer o)->o.key.listing).thenComparingInt(o->o.key.major).thenComparingInt(o->o.key.minor))
          .toList();
    }
    public synchronized Receipt reserve(UUID buyer,VersionKey k,Set<String> granted,UUID transactionId) {
        Objects.requireNonNull(buyer);Objects.requireNonNull(granted);Objects.requireNonNull(transactionId);
        Order previous=orders.get(transactionId);
        if(previous!=null){
            Receipt p=previous.receipt;
            if(!buyer.equals(p.buyer)||!k.equals(p.version)||!granted.equals(previous.permissions))throw new SecurityException("transaction collision");
            return p;
        }
        Offer o=require(k).offer;
        if(!o.approved||buyer.equals(o.seller)||!o.capabilities.equals(granted))throw new SecurityException("unapproved release or capabilities");
        if(balance(buyer)<o.price)throw new IllegalStateException("insufficient credits");
        if(licenses.stream().anyMatch(l->l.buyer.equals(buyer)&&l.listing.equals(k.listing)&&l.major==k.major))throw new IllegalStateException("already licensed");
        if(orders.values().stream().map(Order::receipt).anyMatch(r->r.state==State.ESCROW&&r.buyer.equals(buyer)&&r.version.listing.equals(k.listing)&&r.version.major==k.major))
            throw new IllegalStateException("pending purchase");
        long nextHeld=Math.addExact(held,o.price);
        wallet.put(buyer,balance(buyer)-o.price);held=nextHeld;
        Receipt r=new Receipt(transactionId,buyer,k,o.price,State.ESCROW);orders.put(transactionId,new Order(r,Set.copyOf(granted)));return r;
    }
    public synchronized Receipt settle(UUID buyer,UUID tx,boolean accept){
        Order o=Optional.ofNullable(orders.get(tx)).orElseThrow();
        Receipt r=o.receipt;
        if(!buyer.equals(r.buyer))throw new SecurityException("not buyer");
        if(r.state!=State.ESCROW)return r;
        Offer release=require(r.version).offer;
        // A release delisted before acceptance is refundable, never silently replaced.
        boolean settle=accept&&release.approved;
        UUID recipient=settle?release.seller:r.buyer;
        long amount=Math.addExact(balance(recipient),r.price);
        wallet.put(recipient,amount);held-=r.price;
        if(settle)licenses.add(new License(r.buyer,r.version.listing,r.version.major,o.permissions));
        Receipt next=new Receipt(tx,r.buyer,r.version,r.price,settle?State.SETTLED:State.REFUNDED);
        orders.put(tx,new Order(next,o.permissions));return next;
    }
    public synchronized boolean canRun(UUID buyer,VersionKey k,Set<String> runtimeCaps) {
        Offer o=require(k).offer;
        if(!o.approved||!o.capabilities.equals(runtimeCaps))return false;
        // Minor updates of a paid major are free, only within the originally granted permissions.
        return licenses.stream().anyMatch(l->l.buyer.equals(buyer)&&l.listing.equals(k.listing)&&l.major==k.major&&l.permissions.containsAll(runtimeCaps));
    }
    // The following deliberately has package access: only a trusted runtime adapter can retrieve it.
    synchronized String sourceForTrustedRuntime(UUID buyer,VersionKey k,Set<String> runtimeCaps){
        if(!canRun(buyer,k,runtimeCaps))throw new SecurityException("no runtime licence");
        return require(k).source;
    }
    private Release require(VersionKey key){return Optional.ofNullable(releases.get(key)).orElseThrow(()->new NoSuchElementException("version"));}
    private static String sha(String source){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
}
