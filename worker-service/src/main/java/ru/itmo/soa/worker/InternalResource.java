package ru.itmo.soa.worker;

import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import java.util.concurrent.CompletionStage;
import ru.itmo.soa.common.Models.*;
import ru.itmo.soa.soap.SoapTypes;

@Path("/internal")
@Produces("application/xml")
public class InternalResource {
    @Inject WorkerSoapBridge soap;

    @POST @Path("/move/{worker}/{from}/{to}")
    public CompletionStage<Worker> move(@HeaderParam("X-Internal-Token") String token,
                                       @PathParam("worker") String worker,
                                       @PathParam("from") String from, @PathParam("to") String to) {
        return soap.call(port -> port.moveWorker(worker, from, to, token)).thenApply(SoapTypes.Worker::toDomain);
    }

    @POST @Path("/index/{org}/{coeff}")
    public CompletionStage<IndexResult> index(@HeaderParam("X-Internal-Token") String token,
                                            @PathParam("org") String org, @PathParam("coeff") String coeff) {
        return soap.call(port -> port.indexOrganizationSalaries(org, coeff, token))
            .thenApply(SoapTypes.IndexResult::toDomain);
    }
}
