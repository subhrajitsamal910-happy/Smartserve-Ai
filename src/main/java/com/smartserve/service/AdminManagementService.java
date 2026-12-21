package com.smartserve.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.response.*;
import com.smartserve.entity.*;
import com.smartserve.exception.*;
import com.smartserve.repository.*;
import com.smartserve.notification.enums.NotificationType;
import com.smartserve.notification.service.NotificationRequestedEvent;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminManagementService {
    private final UserRepository users;
    private final CustomerProfileRepository customers;
    private final ProviderProfileRepository providers;
    private final ProviderDocumentRepository documents;
    private final ProviderServiceRepository providerServices;
    private final AdminAuditLogRepository audits;
    private final ProviderProfileService providerProfileService;
    private final ApplicationEventPublisher events;

    public AdminManagementService(UserRepository users, CustomerProfileRepository customers,
            ProviderProfileRepository providers, ProviderDocumentRepository documents,
            ProviderServiceRepository providerServices, AdminAuditLogRepository audits,
            ProviderProfileService providerProfileService, ApplicationEventPublisher events) {
        this.users = users; this.customers = customers; this.providers = providers;
        this.documents = documents; this.providerServices = providerServices; this.audits = audits;
        this.providerProfileService = providerProfileService;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public AdminProfileResponse profile(long adminId) {
        User u = admin(adminId);
        return new AdminProfileResponse(u.getId(), u.getFullName(), u.getEmail(), u.getRole().getName().name(),
                active(u) ? "ACTIVE" : "INACTIVE", u.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse dashboard() {
        Specification<CustomerProfile> customer = (r, q, b) -> b.equal(r.join("user").get("role").get("name"), RoleName.USER);
        long ct = customers.count(customer);
        long ca = customers.count(customer.and((r,q,b) -> b.isTrue(r.join("user").get("isActive"))));
        long pt = providers.count();
        long suspendedProviders = providers.countBySuspendedAtIsNotNull();
        long totalDocuments = documents.countByArchivedAtIsNullAndDocumentTypeNot(ProviderDocumentType.PROFILE_PHOTO);
        return new AdminDashboardResponse(
                new AdminDashboardResponse.CustomerStatistics(ct, ca, ct-ca),
                new AdminDashboardResponse.ProviderStatistics(pt,
                        providers.countByApprovalStatus(ProviderApprovalStatus.PENDING),
                        providers.countByApprovalStatus(ProviderApprovalStatus.APPROVED),
                        providers.countByApprovalStatus(ProviderApprovalStatus.REJECTED), suspendedProviders),
                new AdminDashboardResponse.VerificationStatistics(
                        totalDocuments,
                        documents.countByVerificationStatusAndArchivedAtIsNullAndDocumentTypeNot(ProviderDocumentStatus.PENDING, ProviderDocumentType.PROFILE_PHOTO),
                        documents.countByVerificationStatusAndArchivedAtIsNullAndDocumentTypeNot(ProviderDocumentStatus.APPROVED, ProviderDocumentType.PROFILE_PHOTO),
                        documents.countByVerificationStatusAndArchivedAtIsNullAndDocumentTypeNot(ProviderDocumentStatus.REJECTED, ProviderDocumentType.PROFILE_PHOTO)),
                new AdminDashboardResponse.AccountStatistics(users.count(), users.countByIsActiveTrue(), users.countByIsActiveFalse()));
    }

    @Transactional(readOnly = true)
    public Page<AdminCustomerResponse> customers(int page, int size, String query, String status, LocalDateTime from, LocalDateTime to, String sortBy, String direction) {
        Specification<CustomerProfile> s = (r,q,b) -> b.equal(r.join("user").get("role").get("name"), RoleName.USER);
        if (query != null && !query.isBlank()) s = s.and((r,q,b) -> {
            var u=r.join("user"); String p="%"+query.trim().toLowerCase(Locale.ROOT)+"%";
            return b.or(b.like(b.lower(u.get("fullName")),p), b.like(b.lower(u.get("email")),p), b.like(b.lower(u.get("phoneNumber")),p));
        });
        if (status != null) {
            if (!status.equalsIgnoreCase("ACTIVE") && !status.equalsIgnoreCase("INACTIVE")
                    && !status.equalsIgnoreCase("SUSPENDED")) throw new IllegalArgumentException("Customer status must be ACTIVE or SUSPENDED.");
            s=s.and((r,q,b) -> b.equal(r.join("user").get("isActive"), status.equalsIgnoreCase("ACTIVE")));
        }
        validateDates(from,to);
        if (from != null) s=s.and((r,q,b) -> b.greaterThanOrEqualTo(r.join("user").get("createdAt"),from));
        if (to != null) s=s.and((r,q,b) -> b.lessThanOrEqualTo(r.join("user").get("createdAt"),to));
        return customers.findAll(s, pageable(page,size,sortBy,direction,"name","email","phoneNumber","createdAt"))
                .map(p -> customerDto(p));
    }

    @Transactional(readOnly = true)
    public AdminCustomerResponse customer(long id) {
        return customers.findById(id)
                .filter(profile -> profile.getUser().getRole() != null
                        && profile.getUser().getRole().getName() == RoleName.USER)
                .map(this::customerDto).orElseThrow(CustomerProfileNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Page<AdminProviderResponse> providers(int page,int size,String query,ProviderApprovalStatus approval,
            IdentityVerificationStatus verification,String account,LocalDateTime from,LocalDateTime to,String sortBy,String direction) {
        Specification<ProviderProfile> s=(r,q,b)->b.equal(r.join("user").get("role").get("name"), RoleName.SERVICE_PROVIDER);
        if (query!=null&&!query.isBlank()) s=s.and((r,q,b)->{var u=r.join("user");String p="%"+query.trim().toLowerCase(Locale.ROOT)+"%";
            return b.or(b.like(b.lower(u.get("fullName")),p),b.like(b.lower(u.get("email")),p),b.like(b.lower(u.get("phoneNumber")),p));});
        if (approval!=null) s=s.and((r,q,b)->b.equal(r.get("approvalStatus"),approval));
        if (verification!=null) s=s.and((r,q,b)->b.equal(r.get("identityVerificationStatus"),verification));
        if (account!=null) {
            if (account.equalsIgnoreCase("SUSPENDED")) s=s.and((r,q,b)->b.isNotNull(r.get("suspendedAt")));
            else if (account.equalsIgnoreCase("ACTIVE")) s=s.and((r,q,b)->b.and(b.isTrue(r.join("user").get("isActive")),b.isNull(r.get("suspendedAt"))));
            else if (account.equalsIgnoreCase("INACTIVE")) s=s.and((r,q,b)->b.and(b.isFalse(r.join("user").get("isActive")),b.isNull(r.get("suspendedAt"))));
            else throw new IllegalArgumentException("Provider account status must be ACTIVE, INACTIVE, or SUSPENDED.");
        }
        validateDates(from,to);
        if (from!=null) s=s.and((r,q,b)->b.greaterThanOrEqualTo(r.join("user").get("createdAt"),from));
        if (to!=null) s=s.and((r,q,b)->b.lessThanOrEqualTo(r.join("user").get("createdAt"),to));
        return providers.findAll(s,pageable(page,size,sortBy,direction,"name","email","phoneNumber","createdAt"))
                .map(this::providerDto);
    }

    @Transactional(readOnly = true)
    public AdminProviderResponse provider(long id) { return providerDto(findProvider(id)); }

    @Transactional
    public AdminProviderResponse decideProvider(long adminId,long id,boolean approve,String reason) {
        User admin=admin(adminId); ProviderProfile p=findProviderForUpdate(id); User owner=p.getUser();
        if (!active(owner) || p.getSuspendedAt() != null) throw new ProviderProfileConflictException("Inactive or suspended providers cannot be approved or rejected.");
        if (approve) {
            if (p.getApprovalStatus()!=ProviderApprovalStatus.PENDING && p.getApprovalStatus()!=ProviderApprovalStatus.REJECTED)
                throw new ProviderProfileConflictException("Provider is not in an eligible approval state.");
            if (!providerProfileService.getCompletion(owner.getId()).missingFields().isEmpty())
                throw new ProviderProfileConflictException("Provider profile is incomplete.");
            boolean photo=documents.findTopByProviderProfileIdAndDocumentTypeAndArchivedAtIsNullOrderByIdDesc(id,ProviderDocumentType.PROFILE_PHOTO).isPresent();
            boolean governmentId=documents.findTopByProviderProfileIdAndDocumentTypeInAndArchivedAtIsNullOrderByIdDesc(
                            id, List.of(ProviderDocumentType.GOVERNMENT_ID, ProviderDocumentType.IDENTITY_PROOF,
                                    ProviderDocumentType.AADHAAR_SUPPORTING_DOCUMENT))
                    .map(d->d.getVerificationStatus()==ProviderDocumentStatus.APPROVED).orElse(false);
            if (!photo || !governmentId || p.getIdentityVerificationStatus()!=IdentityVerificationStatus.VERIFIED)
                throw new ProviderProfileConflictException("A profile photo and approved identity verification document are required.");
            if (providerServices.findAllByProviderProfileId(id).isEmpty()) throw new ProviderProfileConflictException("Provider must complete service details before approval.");
        } else validateReason(reason);
        String previous=p.getApprovalStatus().name(); LocalDateTime now=LocalDateTime.now(ZoneOffset.UTC);
        p.setApprovalStatus(approve?ProviderApprovalStatus.APPROVED:ProviderApprovalStatus.REJECTED); p.setApprovalDate(now);
        p.setApprovalRejectionReason(approve?null:reason.trim());
        audit(admin,approve?AdminActionType.PROVIDER_APPROVED:AdminActionType.PROVIDER_REJECTED,AuditTargetType.PROVIDER,id,previous,p.getApprovalStatus().name(),approve?null:reason.trim());
        publishProviderNotification(p, approve ? NotificationType.PROVIDER_APPROVED : NotificationType.PROVIDER_REJECTED,
                approve ? "Provider account approved" : "Provider application update",
                approve ? "Your service provider account has been approved. Provider features are now available." :
                        "Your service provider application was not approved. Please review your account and contact support if you need assistance.",
                "provider:" + id + ":approval:" + p.getApprovalStatus().name() + ":" + now);
        return providerDto(p);
    }

    @Transactional
    public AdminProviderResponse suspend(long adminId,long id,String reason) {
        validateReason(reason); User admin=admin(adminId); ProviderProfile p=findProviderForUpdate(id);
        if (!active(p.getUser())) throw new ProviderProfileConflictException("Provider account is already inactive.");
        LocalDateTime changedAt = LocalDateTime.now(ZoneOffset.UTC);
        p.getUser().setIsActive(false); p.setSuspendedAt(changedAt); p.setSuspensionReason(reason.trim());
        audit(admin,AdminActionType.PROVIDER_SUSPENDED,AuditTargetType.PROVIDER,id,"ACTIVE","SUSPENDED",reason.trim());
        publishProviderNotification(p, NotificationType.ACCOUNT_SUSPENDED, "Provider account suspended",
                "Your service provider account has been suspended. Please contact Smart Serve AI support for assistance.",
                "provider:" + id + ":suspended:" + changedAt);
        return providerDto(p);
    }

    @Transactional
    public AdminProviderResponse activate(long adminId,long id) {
        User admin=admin(adminId); ProviderProfile p=findProviderForUpdate(id);
        if (p.getSuspendedAt()==null || active(p.getUser())) throw new ProviderProfileConflictException("Only administratively suspended providers can be activated.");
        LocalDateTime changedAt = LocalDateTime.now(ZoneOffset.UTC);
        p.getUser().setIsActive(true); p.setSuspendedAt(null); p.setSuspensionReason(null);
        audit(admin,AdminActionType.PROVIDER_ACTIVATED,AuditTargetType.PROVIDER,id,"SUSPENDED","ACTIVE",null);
        publishProviderNotification(p, NotificationType.ACCOUNT_REACTIVATED, "Provider account reactivated",
                "Your service provider account has been reactivated.",
                "provider:" + id + ":reactivated:" + changedAt);
        return providerDto(p);
    }

    @Transactional(readOnly = true)
    public Page<AdminAuditLogResponse> auditLogs(int page,int size,AdminActionType action,AuditTargetType target,Long adminId,LocalDateTime from,LocalDateTime to) {
        if(page<0||size<1)throw new IllegalArgumentException("Page must be non-negative and size must be positive.");
        validateDates(from,to);
        Specification<AdminAuditLog> s=(r,q,b)->b.conjunction();
        if(action!=null)s=s.and((r,q,b)->b.equal(r.get("action"),action));
        if(target!=null)s=s.and((r,q,b)->b.equal(r.get("targetType"),target));
        if(adminId!=null)s=s.and((r,q,b)->b.equal(r.get("admin").get("id"),adminId));
        if(from!=null)s=s.and((r,q,b)->b.greaterThanOrEqualTo(r.get("timestamp"),from));
        if(to!=null)s=s.and((r,q,b)->b.lessThanOrEqualTo(r.get("timestamp"),to));
        return audits.findAll(s,PageRequest.of(page,Math.min(size,100),Sort.by(Sort.Direction.DESC,"timestamp","id")))
                .map(a->new AdminAuditLogResponse(a.getId(),a.getAdmin().getId(),a.getAdmin().getEmail(),a.getAction(),a.getTargetType(),a.getTargetId(),a.getPreviousStatus(),a.getNewStatus(),a.getReason(),a.getTimestamp()));
    }

    @Transactional
    public AdminProviderDocumentResponse auditDocumentDecision(long adminId,long providerId,long documentId,boolean approve,String reason) {
        User admin=admin(adminId); findProvider(providerId);
        ProviderDocument d=documents.findByIdAndProviderProfileIdAndArchivedAtIsNull(documentId,providerId).orElseThrow(ProviderDocumentNotFoundException::new);
        return reviewDocument(admin, d, adminId, approve, reason);
    }

    @Transactional
    public AdminProviderDocumentResponse auditDocumentDecisionById(long adminId,long documentId,boolean approve,String reason) {
        ProviderDocument d=documents.findById(documentId)
                .filter(value -> value.getArchivedAt()==null && value.getDocumentType()!=ProviderDocumentType.PROFILE_PHOTO)
                .orElseThrow(ProviderDocumentNotFoundException::new);
        findProvider(d.getProviderProfile().getId());
        return reviewDocument(admin(adminId), d, adminId, approve, reason);
    }

    private AdminProviderDocumentResponse reviewDocument(User admin,ProviderDocument d,long adminId,boolean approve,String reason) {
        Long documentId=d.getId();
        String old=d.getVerificationStatus()==null?"PENDING":d.getVerificationStatus().name();
        AdminProviderDocumentResponse reviewed = approve
                ? providerProfileService.approveDocument(adminId,documentId)
                : providerProfileService.rejectDocument(adminId,documentId,reason);
        audit(admin,approve?AdminActionType.DOCUMENT_APPROVED:AdminActionType.DOCUMENT_REJECTED,AuditTargetType.PROVIDER_DOCUMENT,documentId,old,approve?"APPROVED":"REJECTED",reason==null?null:reason.trim());
        return reviewed;
    }

    public List<AdminProviderDocumentResponse> documents(long providerId) {
        findProvider(providerId);
        return providerProfileService.listAdminDocuments(providerId);
    }
    public AdminProviderDocumentResponse document(long providerId,long documentId) {
        findProvider(providerId);
        return providerProfileService.getAdminDocument(providerId,documentId);
    }

    private void audit(User admin,AdminActionType action,AuditTargetType type,Long id,String old,String next,String reason) {
        AdminAuditLog a=new AdminAuditLog(); a.setAdmin(admin);a.setAction(action);a.setTargetType(type);a.setTargetId(id);a.setPreviousStatus(old);a.setNewStatus(next);a.setReason(reason);audits.save(a);
    }
    private void publishProviderNotification(ProviderProfile provider, NotificationType type, String title,
            String message, String eventKey) {
        events.publishEvent(new NotificationRequestedEvent(provider.getUser().getId(), eventKey, title, message,
                type, "PROVIDER", provider.getId(), "Smart Serve AI account update", message));
    }
    private User admin(long id) { return users.findById(id).filter(u->active(u)&&u.getRole()!=null&&u.getRole().getName()==RoleName.ADMIN).orElseThrow(()->new AccessDeniedException("Admin access required.")); }
    private ProviderProfile findProvider(long id) { return providers.findById(id)
            .filter(p -> p.getUser().getRole() != null && p.getUser().getRole().getName() == RoleName.SERVICE_PROVIDER)
            .orElseThrow(ProviderProfileNotFoundException::new); }
    private ProviderProfile findProviderForUpdate(long id) { return providers.findByIdForAdminUpdate(id)
            .filter(p -> p.getUser().getRole() != null && p.getUser().getRole().getName() == RoleName.SERVICE_PROVIDER)
            .orElseThrow(ProviderProfileNotFoundException::new); }
    private AdminCustomerResponse customerDto(CustomerProfile c) { User u=c.getUser();return new AdminCustomerResponse(c.getId(),u.getFullName(),u.getEmail(),u.getPhoneNumber(),active(u)?"ACTIVE":"SUSPENDED",u.getCreatedAt()); }
    private AdminProviderResponse providerDto(ProviderProfile p) { User u=p.getUser();return new AdminProviderResponse(p.getId(),u.getFullName(),u.getEmail(),u.getPhoneNumber(),"/api/admin/providers/"+p.getId()+"/photo",p.getYearsOfExperience(),p.getCity()+", "+p.getState(),p.getApprovalStatus(),p.getIdentityVerificationStatus(),p.getSuspendedAt()!=null?"SUSPENDED":active(u)?"ACTIVE":"INACTIVE",u.getCreatedAt()); }
    private boolean active(User u){return Boolean.TRUE.equals(u.getIsActive());}
    private void validateDates(LocalDateTime from,LocalDateTime to){if(from!=null&&to!=null&&from.isAfter(to))throw new IllegalArgumentException("Start date must not be after end date.");}
    private boolean hasText(String s){return s!=null&&!s.isBlank();}
    private void validateReason(String s){if(s==null||s.trim().length()<10||s.trim().length()>500)throw new IllegalArgumentException("Reason must be between 10 and 500 characters.");}
    private Pageable pageable(int page,int size,String sortBy,String direction,String... allowed){if(page<0||size<1)throw new IllegalArgumentException("Page must be non-negative and size must be positive.");String prop=switch(sortBy==null?"createdAt":sortBy){case "name"->"user.fullName";case "email"->"user.email";case "phoneNumber"->"user.phoneNumber";case "createdAt"->"user.createdAt";default->throw new IllegalArgumentException("Unsupported sort field.");};return PageRequest.of(page,Math.min(size,100),Sort.by(Sort.Direction.fromString(direction==null?"DESC":direction),prop));}
}
