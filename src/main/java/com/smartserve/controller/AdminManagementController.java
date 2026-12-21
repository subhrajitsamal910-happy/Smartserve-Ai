package com.smartserve.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.smartserve.dto.request.ProviderDocumentRejectionRequest;
import com.smartserve.dto.response.*;
import com.smartserve.entity.*;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.AdminManagementService;
import com.smartserve.service.ProviderProfileService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminManagementController {
    private final AdminManagementService admin;
    private final ProviderProfileService providerProfiles;
    public AdminManagementController(AdminManagementService admin,ProviderProfileService providerProfiles){this.admin=admin;this.providerProfiles=providerProfiles;}

    @GetMapping("/profile") public ResponseEntity<ApiResponse<AdminProfileResponse>> profile(Authentication a){return ok("Admin profile retrieved successfully.",admin.profile(id(a)));}
    @GetMapping("/dashboard") public ResponseEntity<ApiResponse<AdminDashboardResponse>> dashboard(){return ok("Dashboard statistics retrieved successfully.",admin.dashboard());}

    @GetMapping("/customers") public ResponseEntity<ApiResponse<PageResponse<AdminCustomerResponse>>> customers(
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(required=false) String query,
            @RequestParam(required=false) String status,@RequestParam(required=false) LocalDateTime from,@RequestParam(required=false) LocalDateTime to,
            @RequestParam(defaultValue="createdAt") String sortBy,@RequestParam(defaultValue="DESC") String direction){return ok("Customers retrieved successfully.",PageResponse.from(admin.customers(page,size,query,status,from,to,sortBy,direction)));}
    @GetMapping("/customers/search") public ResponseEntity<ApiResponse<PageResponse<AdminCustomerResponse>>> searchCustomers(
            @RequestParam(required=false) String query,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return ok("Customer search completed.",PageResponse.from(admin.customers(page,size,query,null,null,null,"createdAt","DESC")));}
    @GetMapping("/customers/{id}") public ResponseEntity<ApiResponse<AdminCustomerResponse>> customer(@PathVariable Long id){return ok("Customer retrieved successfully.",admin.customer(id));}

    @GetMapping("/providers") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> providers(
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(required=false) String query,
            @RequestParam(required=false) ProviderApprovalStatus approvalStatus,@RequestParam(required=false) IdentityVerificationStatus verificationStatus,
            @RequestParam(required=false) String accountStatus,@RequestParam(required=false) LocalDateTime from,@RequestParam(required=false) LocalDateTime to,
            @RequestParam(defaultValue="createdAt") String sortBy,@RequestParam(defaultValue="DESC") String direction){return ok("Providers retrieved successfully.",PageResponse.from(admin.providers(page,size,query,approvalStatus,verificationStatus,accountStatus,from,to,sortBy,direction)));}
    @GetMapping("/providers/search") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> searchProviders(
            @RequestParam(required=false) String query,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return ok("Provider search completed.",PageResponse.from(admin.providers(page,size,query,null,null,null,null,null,"createdAt","DESC")));}
    @GetMapping("/providers/pending") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> pending(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return byApproval(ProviderApprovalStatus.PENDING,page,size);}
    @GetMapping("/providers/approved") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> approved(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return byApproval(ProviderApprovalStatus.APPROVED,page,size);}
    @GetMapping("/providers/rejected") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> rejected(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return byApproval(ProviderApprovalStatus.REJECTED,page,size);}
    @GetMapping("/providers/suspended") public ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> suspended(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return ok("Suspended providers retrieved.",PageResponse.from(admin.providers(page,size,null,null,null,"SUSPENDED",null,null,"createdAt","DESC")));}
    @GetMapping("/providers/{id}") public ResponseEntity<ApiResponse<AdminProviderResponse>> provider(@PathVariable Long id){return ok("Provider retrieved successfully.",admin.provider(id));}
    @GetMapping("/providers/{id}/photo") public ResponseEntity<byte[]> providerPhoto(@PathVariable Long id){PrivateFileContent f=providerProfiles.getAdminProviderPhoto(id);return ResponseEntity.ok().contentType(MediaType.parseMediaType(safeType(f.contentType()))).header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noStore()).body(f.content());}
    @PatchMapping("/providers/{id}/approve") public ResponseEntity<ApiResponse<AdminProviderResponse>> approveProvider(Authentication a,@PathVariable Long id){return ok("Provider approved.",admin.decideProvider(id(a),id,true,null));}
    @PatchMapping("/providers/{id}/reject") public ResponseEntity<ApiResponse<AdminProviderResponse>> rejectProvider(Authentication a,@PathVariable Long id,@Valid @RequestBody ProviderDocumentRejectionRequest r){return ok("Provider rejected.",admin.decideProvider(id(a),id,false,r.getReason()));}
    @PatchMapping("/providers/{id}/suspend") public ResponseEntity<ApiResponse<AdminProviderResponse>> suspend(Authentication a,@PathVariable Long id,@Valid @RequestBody ProviderDocumentRejectionRequest r){return ok("Provider suspended.",admin.suspend(id(a),id,r.getReason()));}
    @PatchMapping("/providers/{id}/activate") public ResponseEntity<ApiResponse<AdminProviderResponse>> activate(Authentication a,@PathVariable Long id){return ok("Provider activated.",admin.activate(id(a),id));}

    @GetMapping("/providers/{providerId}/documents") public ResponseEntity<ApiResponse<java.util.List<AdminProviderDocumentResponse>>> documents(@PathVariable Long providerId){return ok("Provider documents retrieved.",admin.documents(providerId));}
    @GetMapping("/providers/{providerId}/documents/{documentId}") public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> document(@PathVariable Long providerId,@PathVariable Long documentId){return ok("Provider document retrieved.",admin.document(providerId,documentId));}
    @GetMapping("/providers/{providerId}/documents/{documentId}/download") public ResponseEntity<byte[]> download(@PathVariable Long providerId,@PathVariable Long documentId){admin.document(providerId,documentId);PrivateFileContent f=providerProfiles.getAdminDocumentFile(documentId);String type=safeType(f.contentType());return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(f.fileName(),StandardCharsets.UTF_8).build().toString()).header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noStore()).body(f.content());}
    @PatchMapping("/providers/{providerId}/documents/{documentId}/approve") public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> approveDocument(Authentication a,@PathVariable Long providerId,@PathVariable Long documentId){admin.auditDocumentDecision(id(a),providerId,documentId,true,null);return ok("Provider document approved.",admin.document(providerId,documentId));}
    @PatchMapping("/providers/{providerId}/documents/{documentId}/reject") public ResponseEntity<ApiResponse<AdminProviderDocumentResponse>> rejectDocument(Authentication a,@PathVariable Long providerId,@PathVariable Long documentId,@Valid @RequestBody ProviderDocumentRejectionRequest r){admin.auditDocumentDecision(id(a),providerId,documentId,false,r.getReason());return ok("Provider document rejected.",admin.document(providerId,documentId));}
    @GetMapping("/audit-logs") public ResponseEntity<ApiResponse<PageResponse<AdminAuditLogResponse>>> auditLogs(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(required=false) AdminActionType action,@RequestParam(required=false) AuditTargetType targetType,@RequestParam(required=false) Long adminId,@RequestParam(required=false) LocalDateTime from,@RequestParam(required=false) LocalDateTime to){return ok("Audit logs retrieved.",PageResponse.from(admin.auditLogs(page,size,action,targetType,adminId,from,to)));}

    private ResponseEntity<ApiResponse<PageResponse<AdminProviderResponse>>> byApproval(ProviderApprovalStatus s,int p,int n){return ok("Providers retrieved successfully.",PageResponse.from(admin.providers(p,n,null,s,null,null,null,null,"createdAt","DESC")));}
    private Long id(Authentication a){return ((SmartServeUserDetails)a.getPrincipal()).getId();}
    private String safeType(String value){return value!=null&&java.util.Set.of("application/pdf","image/jpeg","image/png").contains(value.toLowerCase())?value:"application/octet-stream";}
    private <T> ResponseEntity<ApiResponse<T>> ok(String message,T value){return ResponseEntity.ok(ApiResponse.success(message,value));}
}
