package ru.itmo.soa.common;

import java.util.List;
import java.util.Map;
import ru.itmo.soa.common.Models.*;

/** Business contract shared by the Worker web and EJB modules. */
public interface WorkerOperations {
    WorkerPage list(Map<String, List<String>> query);
    Worker create(WorkerInput input);
    Worker get(String id);
    Worker update(String id, WorkerInput input);
    void delete(String id);
    SalarySum sum();
    WorkerCount count(String value);
    SalaryList unique();
    Worker move(String token, String worker, String from, String to);
    IndexResult index(String token, String organization, String coefficient);
}
