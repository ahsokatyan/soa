package ru.itmo.soa.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import jakarta.xml.bind.annotation.XmlType;
import java.util.List;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.Models;

public final class WorkerSoapTypes {
    private WorkerSoapTypes() {}

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "QueryParameter", propOrder = {"name", "value"})
    public static class QueryParameter {
        @XmlElement(required = true) public String name;
        @XmlElement(required = true) public String value;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "WorkerPage", propOrder = {"page", "size", "totalPages", "totalElements", "workers"})
    public static class WorkerPage {
        public int page;
        public int size;
        public int totalPages;
        public long totalElements;
        @XmlElementWrapper(name = "workers")
        @XmlElement(name = "worker")
        public List<SoapTypes.Worker> workers;

        public static WorkerPage from(Models.WorkerPage source) {
            var result = new WorkerPage();
            result.page = source.page;
            result.size = source.size;
            result.totalPages = source.totalPages;
            result.totalElements = source.totalElements;
            result.workers = source.workers.stream().map(SoapTypes.Worker::from).toList();
            return result;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "Salaries", propOrder = {"values"})
    public static class Salaries {
        @XmlElement(name = "salary") public List<Float> values;

        public static Salaries from(Models.SalaryList source) {
            var result = new Salaries();
            result.values = source.values;
            return result;
        }
    }

    public static Models.WorkerInput toInput(SoapTypes.WorkerInput source) {
        if (source == null) {
            throw ApiException.bad("Требуется элемент worker");
        }
        var result = new Models.WorkerInput();
        result.name = source.name;
        result.salary = source.salary;
        result.startDate = source.startDate;
        result.position = source.position;
        result.status = source.status;
        result.organizationId = source.organizationId;
        if (source.coordinates != null) {
            result.coordinates = new Models.Coordinates();
            result.coordinates.x = source.coordinates.x;
            result.coordinates.y = source.coordinates.y;
        }
        if (source.person != null) {
            result.person = new Models.Person();
            result.person.height = source.person.height;
            result.person.eyeColor = source.person.eyeColor;
        }
        return result;
    }
}
