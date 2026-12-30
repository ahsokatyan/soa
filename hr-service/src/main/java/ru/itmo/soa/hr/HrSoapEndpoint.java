package ru.itmo.soa.hr;

import jakarta.jws.WebService;
import ru.itmo.soa.soap.HrSoapPort;
import ru.itmo.soa.soap.ServiceFault;
import ru.itmo.soa.soap.SoapTypes.IndexResult;
import ru.itmo.soa.soap.SoapTypes.Worker;

@WebService(
    endpointInterface = "ru.itmo.soa.soap.HrSoapPort",
    serviceName = "HrSoapService",
    portName = "HrSoapPort",
    targetNamespace = HrSoapPort.NAMESPACE
)
public class HrSoapEndpoint implements HrSoapPort {
    private final HrOperations hr;

    public HrSoapEndpoint(HrOperations hr) {
        this.hr = hr;
    }

    @Override public Worker moveWorker(String workerId, String from, String to) throws ServiceFault {
        return ServiceFault.call(() -> Worker.from(hr.move(workerId, from, to)));
    }

    @Override public IndexResult indexOrganizationSalaries(String organizationId, String coefficient)
        throws ServiceFault {
        return ServiceFault.call(() -> IndexResult.from(hr.index(organizationId, coefficient)));
    }
}
