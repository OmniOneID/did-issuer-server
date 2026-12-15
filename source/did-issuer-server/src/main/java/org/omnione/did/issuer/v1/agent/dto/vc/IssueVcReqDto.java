/*
 * Copyright 2024 OmniOne.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.omnione.did.issuer.v1.agent.dto.vc;

import org.omnione.did.base.datamodel.data.AccE2e;
import lombok.*;
import org.omnione.did.base.datamodel.data.DidAuth;


/**
 * request for issue VC.
 */
@Getter
@Setter
@ToString
public class IssueVcReqDto {
    private String id;
    private String txId;
    private AccE2e accE2e;
    private String encReqVc;
    private DidAuth didAuth;

}
