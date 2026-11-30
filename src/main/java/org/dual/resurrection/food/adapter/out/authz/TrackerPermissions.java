package org.dual.resurrection.food.adapter.out.authz;

import java.util.List;
import com.trenolab.hexa.core.authz.domain.Permission;
import com.trenolab.hexa.core.authz.port.in.IPermissionCatalog;
import org.springframework.stereotype.Component;

/** Il permesso del tracker: vedere e gestire cibi, pasti e consumi propri. Etichette {@code authz.permission.tracker:use} e {@code authz.area.tracker}. */
@Component
public class TrackerPermissions implements IPermissionCatalog {

    public static final String USE = "tracker:use";

    @Override
    public List<Permission> permissions() {
        return List.of(Permission.basic(USE));
    }
}
