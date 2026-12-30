package ru.itmo.soa.soap;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import ru.itmo.soa.soap.SoapTypes.IndexResult;
import ru.itmo.soa.soap.SoapTypes.Worker;

@WebService(name = "HrPortType", targetNamespace = HrSoapPort.NAMESPACE)
public interface HrSoapPort {
    String NAMESPACE = "urn:soa:lab4:hr";

    @WebMethod @WebResult(name = "worker")
    Worker moveWorker(@WebParam(name = "workerId") String workerId,
                      @WebParam(name = "from") String from,
                      @WebParam(name = "to") String to) throws ServiceFault;

    @WebMethod @WebResult(name = "result")
    IndexResult indexOrganizationSalaries(@WebParam(name = "organizationId") String organizationId,
                                          @WebParam(name = "coefficient") String coefficient)
        throws ServiceFault;
}
