package com.fis.core.util;

import com.fis.common.util.ValidationUtils;
import com.fis.core.http.IpResolutionContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * @author Phuc Vu Minh
 * @since 05/09/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NetworkUtils {
    
    /**
     * Sentinel IPv4 returned when resolution fails.
     */
    private static final String FALLBACK_IPV4 = "0.0.0.0";
    
    /**
     * Cross-platform NIC exclude list using regex patterns.
     * Covers: Docker/K8s, Hyper-V, VirtualBox/VMware, libvirt/KVM, LXC/LXD, WSL,
     * VPN (TUN/TAP/WireGuard/OpenVPN/Tailscale/ZeroTier), macOS (utun/awdl), tunnels.
     */
    private static final Pattern[] EXCLUDED_NIC_PATTERNS = new Pattern[]{
            // --- Containers / Orchestrators ---
            Pattern.compile("(^|\\b)(docker|podman)\\b|\\b(docker0)\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^veth.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^cni.*|^flannel.*|^weave.*|^calico.*|^kube.*", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^br-.*|^cni0$|^flannel\\.\\.\\d+$", Pattern.CASE_INSENSITIVE),
            
            // --- Hypervisors / Virtual NICs ---
            Pattern.compile("vethernet|hyper-v|default switch", Pattern.CASE_INSENSITIVE), // Windows Hyper-V
            Pattern.compile("vmware|vbox|virtualbox", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^virbr\\d*$|^vnet.*|^vboxnet.*|^vmnet.*", Pattern.CASE_INSENSITIVE), // libvirt/QEMU/VirtualBox
            
            // --- VPN / Tunnels ---
            Pattern.compile("^tun\\d*$|^tap\\d*$|openvpn|wireguard|^wg\\d*$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("tailscale|zerotier", Pattern.CASE_INSENSITIVE),
            Pattern.compile("isatap|teredo|tunnel", Pattern.CASE_INSENSITIVE),
            
            // --- WSL / Containers on Windows ---
            Pattern.compile("wsl|container", Pattern.CASE_INSENSITIVE),
            
            // --- macOS specifics ---
            Pattern.compile("^utun\\d*$|^awdl\\d*$|^llw\\d*$", Pattern.CASE_INSENSITIVE),
            
            // --- Generic loopback phrasing (extra safety; vẫn có isLoopback() ở nơi khác) ---
            Pattern.compile("loopback", Pattern.CASE_INSENSITIVE)
    };
    
    /**
     * Resolve a friendly host name for logs/telemetry.
     *
     * <p>Order:
     * <ol>
     *   <li>{@code $HOSTNAME} environment variable (common in Docker/K8s)</li>
     *   <li>{@code InetAddress.getLocalHost().getHostName()}</li>
     * </ol>
     *
     * @return a non-blank host name; {@code "unknown-host"} if resolution fails
     */
    public static String resolveHostName() {
        String envHost = System.getenv("HOSTNAME");
        if (!ValidationUtils.isNullOrEmpty(envHost)) {
            return envHost.trim();
        }
        
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown-host";
        }
    }
    
    /**
     * Resolve a local IPv4 address suitable for tagging logs/metrics.
     *
     * <p>Order:
     * <ol>
     *   <li>First site-local IPv4 (10/172.16-31/192.168 ranges)</li>
     *   <li>First non-loopback IPv4</li>
     *   <li>{@code InetAddress.getLocalHost().getHostAddress()}</li>
     * </ol>
     *
     * <p>Does not perform outward NAT/public IP detection.</p>
     *
     * @return IPv4 string if available; may return IPv6 from {@code getLocalHost()}
     * as a last resort; returns {@code "0.0.0.0"} on failure
     */
    public static String resolveHostIp() {
        try {
            String fallbackIpv4 = null;
            
            Enumeration<NetworkInterface> nics = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nic : Collections.list(nics)) {
                if (!isUsableNic(nic)) {
                    continue;
                }
                for (InetAddress addr : Collections.list(nic.getInetAddresses())) {
                    // Best choice: site-local IPv4
                    if (isSiteLocalIpv4(addr)) {
                        return addr.getHostAddress();
                    }
                    // Store first non-loopback IPv4 as a fallback
                    if (fallbackIpv4 == null && isNonLoopbackIpv4(addr)) {
                        fallbackIpv4 = addr.getHostAddress();
                    }
                }
            }
            
            if (fallbackIpv4 != null) {
                return fallbackIpv4;
            }
            
            // Last resort (may be IPv6)
            return InetAddress.getLocalHost().getHostAddress();
        } catch (Exception e) {
            return FALLBACK_IPV4;
        }
    }
    
    /**
     * Resolve client IP address, considering common proxy headers.
     *
     * <p>Order:
     * <ol>
     *   <li>X-Forwarded-For (first valid; optionally prefer public)</li>
     *   <li>Forwarded (RFC 7239: {@code for=...})</li>
     *   <li>X-Real-IP / CF-Connecting-IP / True-Client-IP / X-Client-IP /
     *       X-Cluster-Client-IP / X-Forwarded</li>
     *   <li>{@code request.getRemoteAddr()}</li>
     * </ol>
     *
     * <p><b>Security:</b> Only trust these headers when set by a trusted reverse proxy.</p>
     *
     * @param request current HTTP servlet request
     * @return best-effort client IP string; "0.0.0.0" on total failure
     */
    public static String resolveClientIp(HttpServletRequest request) {
        return resolveClientIp(request, true);
    }
    
    /**
     * Resolve client IP with an option to prefer "public" addresses.
     *
     * @param request             current HTTP servlet request
     * @param preferPublicAddress if true, pick the first public IP from candidate lists
     * @return best-effort client IP string; "0.0.0.0" on total failure
     */
    public static String resolveClientIp(HttpServletRequest request, boolean preferPublicAddress) {
        return resolveClientIp(ServletIpContext.of(request), preferPublicAddress);
    }
    
    /**
     * Resolve client IP with an option to prefer "public" addresses.
     *
     * @param ctx                 abstraction over headers/remote addresses
     * @param preferPublicAddress if true, pick the first public IP from candidate lists
     * @return best-effort client IP string; "0.0.0.0" on total failure
     */
    public static String resolveClientIp(IpResolutionContext ctx, boolean preferPublicAddress) {
        if (ctx == null) {
            return FALLBACK_IPV4;
        }
        
        // X-Forwarded-For: may contain comma-separated list (client, proxy1, proxy2, ...)
        String xff = ctx.getHeader("X-Forwarded-For");
        String ip = pickFromXForwardedFor(xff, preferPublicAddress);
        if (ip != null) {
            return ip;
        }
        
        // Forwarded (RFC 7239)
        String fwd = ctx.getHeader("Forwarded");
        ip = pickFromForwarded(fwd, preferPublicAddress);
        if (ip != null) {
            return ip;
        }
        
        // Other de-facto headers used by various proxies/CDNs
        String[] singleIpHeaders = new String[]{
                "X-Real-IP",
                "CF-Connecting-IP",
                "True-Client-IP",
                "X-Client-IP",
                "X-Cluster-Client-IP",
                "X-Forwarded"
        };
        
        for (String h : singleIpHeaders) {
            String v = ctx.getHeader(h);
            ip = firstValidIp(v, preferPublicAddress);
            if (ip != null) {
                return ip;
            }
        }
        
        // Fallback: remote addr (may be proxy if no trusted headers were present)
        try {
            String remote = ctx.getRemoteAddr();
            InetAddress addr = toInetAddress(remote);
            if (addr != null) {
                return addr.getHostAddress();
            }
        } catch (Exception ignored) {
            // Fall through
        }
        
        return FALLBACK_IPV4;
    }
    
    // region Helpers
    
    /**
     * A NIC is usable if it is up, not loopback, and not virtual.
     */
    private static boolean isUsableNic(NetworkInterface nic) {
        try {
            if (nic == null) {
                return false;
            }
            if (!nic.isUp() || nic.isLoopback() || nic.isVirtual() || nic.isPointToPoint()) {
                return false;
            }
            return !isExcludedNicByName(nic);
        } catch (Exception ignored) {
            return false;
        }
    }
    
    /**
     * Returns true if the NIC name/displayName matches any excluded pattern.
     * Keep logic simple to preserve low cyclomatic complexity.
     */
    private static boolean isExcludedNicByName(NetworkInterface nic) {
        String dn = nic.getDisplayName() == null ? "" : nic.getDisplayName();
        String nm = nic.getName() == null ? "" : nic.getName();
        String haystack = (dn + " " + nm).toLowerCase(Locale.ROOT);
        for (Pattern p : EXCLUDED_NIC_PATTERNS) {
            if (p.matcher(haystack).find()) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Non-loopback IPv4 address.
     */
    private static boolean isNonLoopbackIpv4(InetAddress addr) {
        return (addr instanceof Inet4Address) && !addr.isLoopbackAddress();
    }
    
    /**
     * Site-local (private) IPv4 and not loopback.
     */
    private static boolean isSiteLocalIpv4(InetAddress addr) {
        return (addr instanceof Inet4Address) && !addr.isLoopbackAddress() && addr.isSiteLocalAddress();
    }
    
    /**
     * Return a valid IP string if input looks like an IP; returns null otherwise.
     */
    private static String firstValidIp(String candidate, boolean preferPublic) {
        if (ValidationUtils.isNullOrEmpty(candidate) || "unknown".equalsIgnoreCase(candidate)) {
            return null;
        }
        InetAddress addr = toInetAddress(stripPortAndScope(candidate));
        if (addr == null) {
            return null;
        }
        if (preferPublic && !isPublicAddress(addr)) {
            return null;
        }
        return addr.getHostAddress();
    }
    
    /**
     * Pick first (optionally public) IP from Forwarded (RFC 7239) header.
     */
    private static String pickFromForwarded(String forwarded, boolean preferPublic) {
        if (ValidationUtils.isNullOrEmpty(forwarded)) {
            return null;
        }
        
        String[] firstValidHolder = new String[1];
        
        // Split list of forwarded-elements by comma
        String[] elements = forwarded.split(",");
        for (String elem : elements) {
            // Each element may have params: for=..., proto=..., by=...
            String[] params = elem.split(";");
            for (String p : params) {
                String kv = p.trim();
                boolean isFor = kv.length() >= 4 && kv.regionMatches(true, 0, "for=", 0, 4);
                if (isFor) {
                    String value = stripQuotes(kv.substring(4).trim()); // After "for="
                    String chosen = evaluateCandidate(value, preferPublic, firstValidHolder);
                    if (chosen != null) {
                        return chosen;
                    }
                }
            }
        }
        
        return firstValidHolder[0];
    }
    
    /**
     * Evaluate a candidate string (IP:port / hostname) and update chosen/firstValid.
     */
    private static String evaluateCandidate(String raw,
                                            boolean preferPublic,
                                            String[] firstValidHolder) {
        InetAddress addr = toInetAddress(stripPortAndScope(raw));
        if (addr == null) {
            return null;
        }
        if (firstValidHolder[0] == null) {
            firstValidHolder[0] = addr.getHostAddress();
        }
        if (preferPublic && isPublicAddress(addr)) {
            return addr.getHostAddress();
        }
        return null;
    }
    
    /**
     * Pick first (optionally public) IP from X-Forwarded-For header value.
     */
    private static String pickFromXForwardedFor(String xff, boolean preferPublic) {
        if (ValidationUtils.isNullOrEmpty(xff)) {
            return null;
        }
        
        String[] firstValidHolder = new String[1];
        String[] parts = xff.split(",");
        for (String raw : parts) {
            String token = stripQuotes(raw).trim();
            boolean usable = !token.isEmpty() && !"unknown".equalsIgnoreCase(token);
            if (usable) {
                String chosen = evaluateCandidate(token, preferPublic, firstValidHolder);
                if (chosen != null) {
                    return chosen;
                }
            }
        }
        
        return firstValidHolder[0];
    }
    
    /**
     * Determine if an InetAddress looks "public" (non-loopback, non-private, non-link-local, non-ULA).
     *
     * <p>Rules:
     * <ul>
     *   <li>Exclude any-local, loopback, link-local, multicast.</li>
     *   <li>Exclude IPv4 site-local (10/8, 172.16/12, 192.168/16), 169.254/16, 100.64/10 (CGNAT).</li>
     *   <li>Exclude IPv6 ULA (fc00::/7).</li>
     * </ul>
     */
    private static boolean isPublicAddress(InetAddress addr) {
        if (addr == null) {
            return false;
        }
        if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress() || addr.isMulticastAddress()) {
            return false;
        }
        if (addr.isSiteLocalAddress()) { // 10/8, 172.16/12, 192.168/16 (and deprecated IPv6 site-local)
            return false;
        }
        
        if (addr instanceof Inet4Address) {
            byte[] b = addr.getAddress();
            int first = b[0] & 0xFF;
            int second = b[1] & 0xFF;
            
            // 169.254.0.0/16 (IPv4 link-local)
            if (first == 169 && second == 254) {
                return false;
            }
            
            // 100.64.0.0/10 (Carrier-Grade NAT)
            return first != 100 || (second < 64 || second > 127);
        } else if (addr instanceof Inet6Address) {
            byte[] b = addr.getAddress();
            int first = b[0] & 0xFF;
            
            // fc00::/7 (Unique Local Address)
            return (first & 0xFE) != 0xFC;
        }
        return true;
    }
    
    /**
     * Strip quotes, surrounding brackets for IPv6, and any port/scope suffixes.
     */
    private static String stripPortAndScope(String s) {
        if (s == null) {
            return "";
        }
        String v = s.trim();
        
        // Remove quotes
        v = stripQuotes(v);
        
        // If bracketed IPv6 like [2001:db8::1]:443 -> 2001:db8::1
        if (v.startsWith("[")) {
            int end = v.indexOf(']');
            if (end > 0) {
                v = v.substring(1, end);
            }
        } else {
            // If exactly one colon, treat as host:port (IPv4 or hostname)
            int first = v.indexOf(':');
            int last = v.lastIndexOf(':');
            if (first > 0 && first == last) {
                v = v.substring(0, first);
            }
        }
        
        // Remove IPv6 zone id (e.g. %eth0)
        int zone = v.indexOf('%');
        if (zone > 0) {
            v = v.substring(0, zone);
        }
        
        return v.trim();
    }
    
    /**
     * Strip leading/trailing double quotes if present.
     */
    private static String stripQuotes(String s) {
        if (s == null) {
            return "";
        }
        String v = s.trim();
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }
    
    /**
     * Turn a string into InetAddress without throwing; returns null if invalid.
     */
    private static InetAddress toInetAddress(String input) {
        if (ValidationUtils.isNullOrEmpty(input)) {
            return null;
        }
        try {
            return InetAddress.getByName(input.trim());
        } catch (Exception e) {
            return null;
        }
    }
    
    private record ServletIpContext(HttpServletRequest request) implements IpResolutionContext {
        static ServletIpContext of(HttpServletRequest request) {
            return new ServletIpContext(request);
        }
        
        @Override
        public String getHeader(String name) {
            return request != null ? request.getHeader(name) : null;
        }
        
        @Override
        public String getRemoteAddr() {
            return request != null ? request.getRemoteAddr() : null;
        }
    }
    
    // endregion
}
