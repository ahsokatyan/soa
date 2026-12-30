package ru.itmo.soa.hr;

import org.springframework.stereotype.Service;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.Models.IndexResult;
import ru.itmo.soa.common.Models.Worker;
import ru.itmo.soa.common.Validation;

@Service
public class HrOperations {
    private final WorkerClient worker;

    public HrOperations(WorkerClient worker) {
        this.worker = worker;
    }

    public Worker move(String workerId, String from, String to) {
        int id = Validation.workerId(workerId);
        long source = Validation.positiveLong(from, "id-from");
        long target = Validation.positiveLong(to, "id-to");
        if (source == target) {
            throw new ApiException(409, "ORGANIZATION_MOVE_CONFLICT", "Исходная и целевая организации совпадают");
        }
        return worker.post("/internal/move/" + id + "/" + source + "/" + target, Worker.class, "worker");
    }

    public IndexResult index(String organizationId, String coefficient) {
        long id = Validation.positiveLong(organizationId, "org-id");
        double value = Validation.coefficient(coefficient == null ? "" : coefficient);
        return worker.post("/internal/index/" + id + "/" + value, IndexResult.class, "indexResult");
    }
}
