package org.omnione.did.issuer.v1.agent.service;

import org.junit.jupiter.api.Test;
import org.omnione.did.base.db.domain.User;
import org.omnione.did.base.exception.OpenDidException;
import org.omnione.did.data.model.did.DidDocument;
import org.omnione.did.data.model.did.Proof;
import org.omnione.did.data.model.vc.VerifiableCredential;
import org.omnione.did.issuer.v1.agent.service.provider.SpringIssueDataProvider;
import org.omnione.did.issuer.v1.agent.service.query.TransactionService;
import org.omnione.did.issuer.v1.agent.service.query.UserQueryService;
import org.omnione.did.issuer.v1.common.service.StorageService;
import org.omnione.did.sdk.issuer.model.data.Holder;
import org.omnione.did.sdk.issuer.model.data.DidAuth;
import org.omnione.did.sdk.issuer.model.common.enums.SubTransactionType;
import org.omnione.did.sdk.issuer.model.domain.SdkIssueProfile;
import org.omnione.did.sdk.issuer.model.domain.SdkTransaction;
import org.omnione.did.sdk.issuer.model.domain.SdkUser;
import org.omnione.did.sdk.issuer.model.domain.SdkVcProfile;
import org.omnione.did.sdk.issuer.model.dto.IssueVcReqDto;
import org.omnione.did.sdk.issuer.model.dto.IssueVcResDto;
import org.omnione.did.sdk.issuer.model.dto.UserInfoDto;
import org.omnione.did.sdk.issuer.protocol.vc.IssueVcProtocol;
import org.omnione.did.sdk.issuer.util.ValidationUtil;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserInitIssueServiceTest {
    @Test
    void proxyIssuanceResolvesUserFromAuthenticatedDid() {
        String did = "did:example:holder";
        UserQueryService users = mock(UserQueryService.class);
        IssueVcProtocol protocol = mock(IssueVcProtocol.class);
        SpringIssueDataProvider provider = mock(SpringIssueDataProvider.class);
        StorageService storage = mock(StorageService.class);
        UserInitIssueService service = new UserInitIssueService(
                protocol, provider, mock(TransactionService.class), users, storage);
        SdkTransaction transaction = SdkTransaction.builder().id(10L).issueProfileId(20L).build();
        SdkVcProfile profile = SdkVcProfile.builder().nonce("nonce").build();
        SdkIssueProfile issueProfile = SdkIssueProfile.builder().vcSchemaId(1L).build();
        Proof proof = mock(Proof.class);
        DidAuth didAuth = DidAuth.builder().did(did).authNonce("nonce").proof(proof).build();
        IssueVcReqDto request = new IssueVcReqDto();
        request.setTxId("tx");
        request.setDidAuth(didAuth);
        DidDocument didDocument = mock(DidDocument.class);
        when(provider.validateAndFindTransaction("tx", SubTransactionType.GENERATE_ISSUE_PROFILE))
                .thenReturn(transaction);
        when(provider.findVcProfileByTransactionId(10L)).thenReturn(profile);
        when(provider.findIssueProfileById(20L)).thenReturn(issueProfile);
        when(storage.findDidDoc(did)).thenReturn(didDocument);
        when(users.findByDidAndVcSchemaId(did, 1L))
                .thenReturn(Optional.of(User.builder().id(405L).did(did).vcSchemaId(1L).data("{}").build()));
        IssueVcResDto response = mock(IssueVcResDto.class);
        when(protocol.issueVcFromProxy(eq(request), eq(transaction), any(UserInfoDto.class)))
                .thenReturn(response);

        try (MockedStatic<ValidationUtil> validation = mockStatic(ValidationUtil.class)) {
            validation.when(() -> ValidationUtil.verifySign(didAuth, didDocument))
                    .thenAnswer(invocation -> {
                        didAuth.setProof(mock(Proof.class));
                        return null;
                    });
            assertSame(response, service.issueVcFromProxy(request));
            validation.verify(() -> ValidationUtil.verifySign(didAuth, didDocument));
        }

        assertEquals(did, profile.getDid());
        assertSame(proof, didAuth.getProof());
        verify(users).findByDidAndVcSchemaId(did, 1L);
        verify(protocol).issueVcFromProxy(eq(request), eq(transaction),
                org.mockito.ArgumentMatchers.argThat(user -> user.getId().equals(405L)));
    }

    @Test
    void missingDidCannotResolveUserWithNullDid() {
        UserQueryService users = mock(UserQueryService.class);
        UserInitIssueService service = new UserInitIssueService(
                mock(IssueVcProtocol.class), mock(SpringIssueDataProvider.class),
                mock(TransactionService.class), users, mock(StorageService.class));

        assertThrows(OpenDidException.class, () -> service.findUserByVcProfileAndVcSchemaId(
                SdkVcProfile.builder().build(), SdkIssueProfile.builder().vcSchemaId(1L).build()));
        verifyNoInteractions(users);
    }

    @Test
    void holderDidSurvivesProfileGenerationAndResolvesUserAtIssuance() {
        String holderDid = "did:example:holder";
        long vcSchemaId = 3L;
        UserQueryService users = mock(UserQueryService.class);
        UserInitIssueService service = new UserInitIssueService(
                mock(IssueVcProtocol.class), mock(SpringIssueDataProvider.class),
                mock(TransactionService.class), users, mock(StorageService.class));

        SdkUser profileUser = service.findUserByHolderAndVcSchemaId(
                Holder.builder().did(holderDid).build(), vcSchemaId);
        SdkVcProfile savedProfile = SdkVcProfile.builder().did(profileUser.getDid()).build();
        SdkIssueProfile issueProfile = SdkIssueProfile.builder().vcSchemaId(vcSchemaId).build();
        when(users.findByDidAndVcSchemaId(holderDid, vcSchemaId))
                .thenReturn(Optional.of(User.builder().id(7L).did(holderDid)
                        .vcSchemaId(vcSchemaId).data("{}").build()));

        UserInfoDto resolved = service.findUserByVcProfileAndVcSchemaId(savedProfile, issueProfile);

        assertEquals(holderDid, savedProfile.getDid());
        assertEquals(7L, resolved.getId());
        assertEquals(ZoneOffset.UTC, resolved.getValidFrom().getOffset());
        assertEquals(20, VerifiableCredential.dateToString(resolved.getValidFrom()).length());
        verify(users).findByDidAndVcSchemaId(holderDid, vcSchemaId);
    }
}
