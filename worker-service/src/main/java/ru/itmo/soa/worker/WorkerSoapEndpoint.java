package ru.itmo.soa.worker;

import jakarta.ejb.EJB;
import jakarta.jws.WebService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.WorkerOperations;
import ru.itmo.soa.soap.ServiceFault;
import ru.itmo.soa.soap.WorkerSoapPort;
import static ru.itmo.soa.soap.SoapTypes.*;
import static ru.itmo.soa.soap.WorkerSoapTypes.*;

@WebService(
    endpointInterface = "ru.itmo.soa.soap.WorkerSoapPort",
    serviceName = "WorkerSoapService",
    portName = "WorkerSoapPort",
    targetNamespace = WorkerSoapPort.NAMESPACE
)
public class WorkerSoapEndpoint implements WorkerSoapPort {
    @EJB WorkerOperations workers;

    @Override public WorkerPage listWorkers(List<QueryParameter> parameters) throws ServiceFault {
        return ServiceFault.call(() -> {
            var query = new LinkedHashMap<String, List<String>>();
            if (parameters != null) {
                for (var parameter : parameters) {
                    if (parameter == null || parameter.name == null || parameter.value == null) {
                        throw ApiException.bad("Параметру запроса нужны имя и значение");
                    }
                    query.computeIfAbsent(parameter.name, name -> new ArrayList<>()).add(parameter.value);
                }
            }
            return WorkerPage.from(workers.list(query));
        });
    }

    @Override public Worker createWorker(WorkerInput worker) throws ServiceFault {
        return ServiceFault.call(() -> Worker.from(workers.create(toInput(worker))));
    }

    @Override public Worker getWorker(String workerId) throws ServiceFault {
        return ServiceFault.call(() -> Worker.from(workers.get(workerId)));
    }

    @Override public Worker updateWorker(String workerId, WorkerInput worker) throws ServiceFault {
        return ServiceFault.call(() -> Worker.from(workers.update(workerId, toInput(worker))));
    }

    @Override public void deleteWorker(String workerId) throws ServiceFault {
        ServiceFault.call(() -> {
            workers.delete(workerId);
            return null;
        });
    }

    @Override public double sumSalaries() throws ServiceFault {
        return ServiceFault.call(() -> workers.sum().value);
    }

    @Override public long countWorkersWithSalaryLessThan(String value) throws ServiceFault {
        return ServiceFault.call(() -> workers.count(value).value);
    }

    @Override public Salaries getUniqueSalaries() throws ServiceFault {
        return ServiceFault.call(() -> Salaries.from(workers.unique()));
    }

    @Override public Worker moveWorker(String workerId, String from, String to, String token) throws ServiceFault {
        return ServiceFault.call(() -> Worker.from(workers.move(token, workerId, from, to)));
    }

    @Override public IndexResult indexOrganizationSalaries(String organizationId, String coefficient, String token)
        throws ServiceFault {
        return ServiceFault.call(() -> IndexResult.from(workers.index(
            token, organizationId, coefficient == null ? "" : coefficient)));
    }
}
