package com.qidian.attendance.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qidian.attendance.config.FlowApiProperties;
import com.qidian.attendance.dto.AuditResponse;
import com.qidian.attendance.dto.FlowDetailResponse;
import com.qidian.attendance.dto.PendingPageResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class FlowApiClient {

    private static final Logger log = LoggerFactory.getLogger(FlowApiClient.class);

    private final FlowApiProperties props;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    public FlowApiClient(FlowApiProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;

        if (props.getBaseUrl() == null || props.getBaseUrl().trim().isEmpty()) {
            throw new IllegalStateException("未配置 flow-api.base-url：请在 application-local.yml 中设置，"
                    + "或使用环境变量 FLOW_API_BASE_URL 覆盖");
        }

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getConnectTimeoutMillis());
        factory.setReadTimeout(props.getReadTimeoutMillis());
        this.restTemplate = new RestTemplate(factory);
    }

    public PendingPageResponse pendingPage(String keyword, String formType, String authorization) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("PageSize", props.getPageSize());
        body.put("PageIndex", props.getPageIndex());
        body.put("corpid", props.getCorpid());
        body.put("keyword", keyword);
        body.put("formType", formType);

        String url = props.getBaseUrl() + "/client/flow/pendingPage";
        HttpHeaders headers = jsonHeaders(authorization);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        byte[] raw;
        try {
            raw = restTemplate.postForObject(url, entity, byte[].class);
        } catch (RestClientResponseException e) {
            throw new FlowApiException("调用待审批分页接口失败: HTTP " + e.getRawStatusCode() + " " + e.getResponseBodyAsString(), e);
        } catch (Exception e) {
            throw new FlowApiException("调用待审批分页接口失败: " + e.getMessage(), e);
        }
        if (raw == null) {
            throw new FlowApiException("待审批分页接口返回为空");
        }
        log.debug("pendingPage keyword={} response={}", keyword, new String(raw, StandardCharsets.UTF_8));
        return parse(raw, PendingPageResponse.class);
    }

    public FlowDetailResponse detail(String id, String taskId, String authorization) {
        URI uri = UriComponentsBuilder.fromHttpUrl(props.getBaseUrl() + "/client/flow/detail")
                .queryParam("corpid", props.getCorpid())
                .queryParam("id", id)
                .queryParam("taskId", taskId)
                .encode()
                .build()
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, normalizeAuthorization(authorization));
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        byte[] raw;
        try {
            ResponseEntity<byte[]> response = restTemplate.exchange(uri, HttpMethod.GET, entity, byte[].class);
            raw = response.getBody();
        } catch (RestClientResponseException e) {
            throw new FlowApiException("调用流程详情接口失败: HTTP " + e.getRawStatusCode() + " " + e.getResponseBodyAsString(), e);
        } catch (Exception e) {
            throw new FlowApiException("调用流程详情接口失败: " + e.getMessage(), e);
        }
        if (raw == null) {
            throw new FlowApiException("流程详情接口返回为空");
        }
        log.debug("detail id={} taskId={} response={}", id, taskId, new String(raw, StandardCharsets.UTF_8));
        return parse(raw, FlowDetailResponse.class);
    }

    public AuditResponse handleAudit(String taskId, String auditType, String comment, String authorization) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("corpid", props.getCorpid());
        body.put("taskId", taskId);
        body.put("auditType", auditType);
        body.put("comment", comment);

        String url = props.getBaseUrl() + "/client/flow/handleAudit";
        HttpHeaders headers = jsonHeaders(authorization);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

        byte[] raw;
        try {
            raw = restTemplate.postForObject(url, entity, byte[].class);
        } catch (RestClientResponseException e) {
            throw new FlowApiException("调用审批接口失败: HTTP " + e.getRawStatusCode() + " " + e.getResponseBodyAsString(), e);
        } catch (Exception e) {
            throw new FlowApiException("调用审批接口失败: " + e.getMessage(), e);
        }
        if (raw == null) {
            throw new FlowApiException("审批接口返回为空");
        }
        log.debug("handleAudit taskId={} response={}", taskId, new String(raw, StandardCharsets.UTF_8));
        return parse(raw, AuditResponse.class);
    }

    public static String normalizeAuthorization(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.regionMatches(true, 0, "authorization:", 0, "authorization:".length())) {
            value = value.substring("authorization:".length()).trim();
        }
        if (value.isEmpty()) {
            return "";
        }
        if (value.regionMatches(true, 0, "bearer ", 0, "bearer ".length())
                || value.regionMatches(true, 0, "basic ", 0, "basic ".length())) {
            return value;
        }
        return "Bearer " + value;
    }

    private HttpHeaders jsonHeaders(String authorization) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set(HttpHeaders.AUTHORIZATION, normalizeAuthorization(authorization));
        return headers;
    }

    private <T> T parse(byte[] raw, Class<T> type) {
        try {
            return objectMapper.readValue(raw, type);
        } catch (IOException e) {
            throw new FlowApiException("解析接口响应失败: " + e.getMessage(), e);
        }
    }
}
