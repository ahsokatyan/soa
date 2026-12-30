package ru.itmo.soa.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.ws.WebFault;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.Models.Violation;

@WebFault(name = "ServiceFault", targetNamespace = SoapTypes.NAMESPACE)
public class ServiceFault extends Exception {
    private final Detail faultInfo;

    public ServiceFault(String message, Detail faultInfo) {
        super(message);
        this.faultInfo = faultInfo;
    }

    public Detail getFaultInfo() {
        return faultInfo;
    }

    public ApiException toApiException() {
        var violations = faultInfo.violations.stream()
            .map(field -> new Violation(field.field, field.message))
            .toList();
        return new ApiException(faultInfo.status, faultInfo.code, faultInfo.message,
            violations.isEmpty() ? null : violations);
    }

    public static <T> T call(Supplier<T> operation) throws ServiceFault {
        try {
            return operation.get();
        } catch (ApiException error) {
            throw from(error);
        }
    }

    public static ServiceFault from(ApiException error) {
        var detail = new Detail();
        detail.status = error.status;
        detail.code = error.code;
        detail.message = error.getMessage();
        if (error.violations != null) {
            for (var violation : error.violations) {
                var field = new FieldViolation();
                field.field = violation.field;
                field.message = violation.message;
                detail.violations.add(field);
            }
        }
        return new ServiceFault(detail.message, detail);
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "ServiceFaultDetail", propOrder = {"status", "code", "message", "violations"})
    public static class Detail {
        public int status;
        @XmlElement(required = true) public String code;
        @XmlElement(required = true) public String message;
        @XmlElement(name = "violation") public List<FieldViolation> violations = new ArrayList<>();
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "FieldViolation", propOrder = {"field", "message"})
    public static class FieldViolation {
        @XmlElement(required = true) public String field;
        @XmlElement(required = true) public String message;
    }
}
