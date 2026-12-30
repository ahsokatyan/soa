package ru.itmo.soa.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlSchemaType;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.bind.annotation.adapters.XmlAdapter;
import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;
import java.time.LocalDate;
import ru.itmo.soa.common.Models;

public final class SoapTypes {
    public static final String NAMESPACE = "urn:soa:lab4:types";

    private SoapTypes() {}

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "Coordinates", propOrder = {"x", "y"})
    public static class Coordinates {
        public Long x;
        public Integer y;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "Person", propOrder = {"height", "eyeColor"})
    public static class Person {
        public Double height;
        public Models.Color eyeColor;
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "WorkerInput", propOrder = {
        "name", "coordinates", "salary", "startDate", "position", "status", "person", "organizationId"
    })
    public static class WorkerInput {
        public String name;
        public Coordinates coordinates;
        public Float salary;
        @XmlJavaTypeAdapter(DateAdapter.class)
        @XmlSchemaType(name = "date")
        public LocalDate startDate;
        public Models.Position position;
        public Models.Status status;
        public Person person;
        public Long organizationId;

        public static WorkerInput from(Models.WorkerInput source) {
            var result = new WorkerInput();
            result.copyFrom(source);
            return result;
        }

        final void copyFrom(Models.WorkerInput source) {
            name = source.name;
            salary = source.salary;
            startDate = source.startDate;
            position = source.position;
            status = source.status;
            organizationId = source.organizationId;
            if (source.coordinates != null) {
                coordinates = new Coordinates();
                coordinates.x = source.coordinates.x;
                coordinates.y = source.coordinates.y;
            }
            if (source.person != null) {
                person = new Person();
                person.height = source.person.height;
                person.eyeColor = source.person.eyeColor;
            }
        }

        final void copyTo(Models.WorkerInput result) {
            result.name = name;
            result.salary = salary;
            result.startDate = startDate;
            result.position = position;
            result.status = status;
            result.organizationId = organizationId;
            if (coordinates != null) {
                result.coordinates = new Models.Coordinates();
                result.coordinates.x = coordinates.x;
                result.coordinates.y = coordinates.y;
            }
            if (person != null) {
                result.person = new Models.Person();
                result.person.height = person.height;
                result.person.eyeColor = person.eyeColor;
            }
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "Worker", propOrder = {"id", "creationDate"})
    public static class Worker extends WorkerInput {
        public Integer id;
        @XmlJavaTypeAdapter(DateAdapter.class)
        @XmlSchemaType(name = "date")
        public LocalDate creationDate;

        public static Worker from(Models.Worker source) {
            var result = new Worker();
            result.id = source.id;
            result.creationDate = source.creationDate;
            result.copyFrom(source);
            return result;
        }

        public Models.Worker toDomain() {
            var result = new Models.Worker();
            result.id = id;
            result.creationDate = creationDate;
            copyTo(result);
            return result;
        }
    }

    @XmlAccessorType(XmlAccessType.FIELD)
    @XmlType(name = "IndexResult", propOrder = {"organizationId", "updatedWorkers"})
    public static class IndexResult {
        public long organizationId;
        public int updatedWorkers;

        public static IndexResult from(Models.IndexResult source) {
            var result = new IndexResult();
            result.organizationId = source.organizationId;
            result.updatedWorkers = source.updatedWorkers;
            return result;
        }

        public Models.IndexResult toDomain() {
            return new Models.IndexResult(organizationId, updatedWorkers);
        }
    }

    public static class DateAdapter extends XmlAdapter<String, LocalDate> {
        @Override public LocalDate unmarshal(String value) {
            return value == null ? null : LocalDate.parse(value);
        }

        @Override public String marshal(LocalDate value) {
            return value == null ? null : value.toString();
        }
    }
}
