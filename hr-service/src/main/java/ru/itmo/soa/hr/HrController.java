package ru.itmo.soa.hr;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.itmo.soa.common.Xml;

@RestController
@RequestMapping(value = "/api/hr", produces = MediaType.APPLICATION_XML_VALUE)
public class HrController {
    private final HrOperations hr;

    public HrController(HrOperations hr) {
        this.hr = hr;
    }

    @PostMapping("/move/{workerId}/{from}/{to}")
    public ResponseEntity<byte[]> move(@PathVariable String workerId, @PathVariable String from,
                                       @PathVariable String to) {
        return xml(hr.move(workerId, from, to));
    }

    @PostMapping("/index/all/{org}/{coeff}")
    public ResponseEntity<byte[]> index(@PathVariable String org, @PathVariable String coeff) {
        return xml(hr.index(org, coeff));
    }

    static ResponseEntity<byte[]> xml(Object value) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_XML).body(Xml.bytes(value));
    }
}
