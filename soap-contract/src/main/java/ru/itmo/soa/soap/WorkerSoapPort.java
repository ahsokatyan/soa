package ru.itmo.soa.soap;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebResult;
import jakarta.jws.WebService;
import java.util.List;
import static ru.itmo.soa.soap.WorkerSoapTypes.*;
import static ru.itmo.soa.soap.SoapTypes.*;

@WebService(name = "WorkerPortType", targetNamespace = WorkerSoapPort.NAMESPACE)
public interface WorkerSoapPort {
    String NAMESPACE = "urn:soa:lab4:worker";

    @WebMethod @WebResult(name = "page")
    WorkerPage listWorkers(@WebParam(name = "parameter") List<QueryParameter> parameters) throws ServiceFault;

    @WebMethod @WebResult(name = "worker")
    Worker createWorker(@WebParam(name = "worker") WorkerInput worker) throws ServiceFault;

    @WebMethod @WebResult(name = "worker")
    Worker getWorker(@WebParam(name = "workerId") String workerId) throws ServiceFault;

    @WebMethod @WebResult(name = "worker")
    Worker updateWorker(@WebParam(name = "workerId") String workerId,
                        @WebParam(name = "worker") WorkerInput worker) throws ServiceFault;

    @WebMethod
    void deleteWorker(@WebParam(name = "workerId") String workerId) throws ServiceFault;

    @WebMethod @WebResult(name = "value")
    double sumSalaries() throws ServiceFault;

    @WebMethod @WebResult(name = "value")
    long countWorkersWithSalaryLessThan(@WebParam(name = "value") String value) throws ServiceFault;

    @WebMethod @WebResult(name = "salaries")
    Salaries getUniqueSalaries() throws ServiceFault;

    @WebMethod @WebResult(name = "worker")
    Worker moveWorker(@WebParam(name = "workerId") String workerId,
                      @WebParam(name = "from") String from,
                      @WebParam(name = "to") String to,
                      @WebParam(name = "internalToken", targetNamespace = NAMESPACE, header = true) String token)
        throws ServiceFault;

    @WebMethod @WebResult(name = "result")
    IndexResult indexOrganizationSalaries(
        @WebParam(name = "organizationId") String organizationId,
        @WebParam(name = "coefficient") String coefficient,
        @WebParam(name = "internalToken", targetNamespace = NAMESPACE, header = true) String token)
        throws ServiceFault;
}
