package org.dual.resurrection.intake.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.ZoneId;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserZoneSetting;
import org.dual.resurrection.intake.port.out.IUserZoneStore;
import org.junit.jupiter.api.Test;

/** Il fuso per utente: scelto > browser > server; solo nomi di regione. Senza Docker. */
class UserZoneServiceTest {

    private final IDataScope scope = mock(IDataScope.class);
    private final IUserZoneStore store = mock(IUserZoneStore.class);
    private final UserZoneService service = new UserZoneService(scope, store);

    UserZoneServiceTest() {
        when(scope.ownerKey()).thenReturn("local");
        when(store.findMine()).thenReturn(Optional.empty());
        when(store.newForMe()).thenAnswer(i -> new UserZoneSetting("local"));
        when(store.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void withoutAnythingTheServerZoneApplies() {
        assertThat(service.zone()).isEqualTo(ZoneId.systemDefault());
        assertThat(service.configured()).isEmpty();
        assertThat(service.browser()).isEmpty();
    }

    @Test
    void theBrowserZoneIsTheDefault() {
        service.remember("Pacific/Auckland");
        assertThat(service.zone()).isEqualTo(ZoneId.of("Pacific/Auckland"));
        service.remember("America/Los_Angeles");
        assertThat(service.zone()).isEqualTo(ZoneId.of("America/Los_Angeles"));
    }

    @Test
    void theChosenZoneBeatsTheBrowserOneUntilItIsRemoved() {
        service.remember("Europe/Rome");
        assertThat(service.configure("Asia/Tokyo")).isTrue();
        verify(store).save(any());
        assertThat(service.zone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
        service.remember("America/New_York");
        assertThat(service.zone()).isEqualTo(ZoneId.of("Asia/Tokyo"));

        service.useBrowser();
        verify(store).deleteMine();
        assertThat(service.zone()).isEqualTo(ZoneId.of("America/New_York"));
    }

    @Test
    void theChosenZoneIsReadFromTheDatabaseOnceAndThenCached() {
        UserZoneSetting saved = new UserZoneSetting("local");
        saved.update(ZoneId.of("Europe/Lisbon"));
        when(store.findMine()).thenReturn(Optional.of(saved));

        assertThat(service.zone()).isEqualTo(ZoneId.of("Europe/Lisbon"));
        assertThat(service.zone()).isEqualTo(ZoneId.of("Europe/Lisbon"));
        verify(store, org.mockito.Mockito.times(1)).findMine();
    }

    @Test
    void onlyRegionNamesAreAccepted() {
        service.remember("Europe/Rome");
        // un offset finirebbe in AT TIME ZONE con il segno invertito: mai accettato
        for (String bad : new String[] {"+05:00", "GMT+2", "not a zone", "", null}) {
            assertThat(service.configure(bad)).isFalse();
            service.remember(bad);
        }
        assertThat(service.zone()).isEqualTo(ZoneId.of("Europe/Rome"));
    }

    @Test
    void eachOwnerHasHisOwnZone() {
        service.remember("Asia/Tokyo");
        when(scope.ownerKey()).thenReturn("other");
        assertThat(service.zone()).isEqualTo(ZoneId.systemDefault());
        service.remember("Europe/Rome");
        when(scope.ownerKey()).thenReturn("local");
        assertThat(service.zone()).isEqualTo(ZoneId.of("Asia/Tokyo"));
    }
}
