package cl.vesper.shipping;

import cl.vesper.exception.ApiException;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shipping/starken/branches")
public class StarkenBranchController {
    private final StarkenBranchDirectory directory;

    public StarkenBranchController(StarkenBranchDirectory directory) {
        this.directory = directory;
    }

    @GetMapping
    List<StarkenBranchDirectory.Branch> list(@RequestParam long cityCode) {
        if (cityCode <= 0) throw ApiException.badRequest("Selecciona una localidad de destino válida.");
        return directory.inCity(cityCode);
    }
}
