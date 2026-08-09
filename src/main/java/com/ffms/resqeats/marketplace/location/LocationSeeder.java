package com.ffms.resqeats.marketplace.location;

import com.ffms.resqeats.marketplace.location.entity.City;
import com.ffms.resqeats.marketplace.location.entity.District;
import com.ffms.resqeats.marketplace.location.repository.CityRepository;
import com.ffms.resqeats.marketplace.location.repository.DistrictRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Seeds Sri Lanka's districts and their main towns.
 *
 * <p>Runs in every profile — unlike the demo seeder, this is reference data the
 * application needs to function, not sample content. Idempotent: it does nothing
 * once any district exists, so restarts and manual edits are safe.</p>
 *
 * <p><strong>The 25 districts are complete.</strong> The town lists are a
 * practical starter set of the main population centres, not an exhaustive
 * gazetteer — Sri Lanka has thousands of villages and Grama Niladhari divisions.
 * Add rows to {@code mkt_city} as you need them; nothing in the code depends on
 * this list being closed.</p>
 *
 * <p>For production, prefer a schema migration over this runner so the reference
 * data is versioned with the schema.</p>
 */
@Component
@Order(1) // reference data before the demo seeder
@RequiredArgsConstructor
@Slf4j
public class LocationSeeder implements ApplicationRunner {

    private final DistrictRepository districtRepository;
    private final CityRepository cityRepository;

    /** {district, town, town, ...} — first element is the district name. */
    private static final String[][] DISTRICTS_AND_TOWNS = {
            // ---- Western ----
            {"Colombo", "Colombo", "Dehiwala-Mount Lavinia", "Moratuwa", "Sri Jayawardenepura Kotte",
                    "Kolonnawa", "Kaduwela", "Homagama", "Maharagama", "Kesbewa", "Piliyandala",
                    "Nugegoda", "Battaramulla", "Rajagiriya", "Hanwella", "Avissawella"},
            {"Gampaha", "Gampaha", "Negombo", "Katunayake", "Ja-Ela", "Wattala", "Kelaniya",
                    "Kadawatha", "Ragama", "Minuwangoda", "Veyangoda", "Nittambuwa", "Divulapitiya",
                    "Mirigama", "Kiribathgoda"},
            {"Kalutara", "Kalutara", "Panadura", "Beruwala", "Aluthgama", "Horana", "Matugama",
                    "Wadduwa", "Bandaragama", "Ingiriya", "Maggona", "Payagala", "Bulathsinhala"},

            // ---- Central ----
            {"Kandy", "Kandy", "Peradeniya", "Katugastota", "Gampola", "Nawalapitiya", "Akurana",
                    "Kadugannawa", "Digana", "Pilimathalawa", "Wattegama"},
            {"Matale", "Matale", "Dambulla", "Sigiriya", "Galewela", "Ukuwela", "Rattota", "Naula"},
            {"Nuwara Eliya", "Nuwara Eliya", "Hatton", "Talawakele", "Ginigathhena", "Maskeliya",
                    "Kotagala", "Ragala", "Walapane"},

            // ---- Southern ----
            {"Galle", "Galle", "Hikkaduwa", "Ambalangoda", "Elpitiya", "Bentota", "Unawatuna",
                    "Baddegama", "Karapitiya", "Ahangama", "Balapitiya"},
            {"Matara", "Matara", "Weligama", "Mirissa", "Akuressa", "Dikwella", "Deniyaya",
                    "Hakmana", "Kamburupitiya", "Gandara"},
            {"Hambantota", "Hambantota", "Tangalle", "Tissamaharama", "Ambalantota", "Beliatta",
                    "Weeraketiya", "Sooriyawewa", "Kataragama"},

            // ---- Northern ----
            {"Jaffna", "Jaffna", "Nallur", "Chavakachcheri", "Point Pedro", "Karainagar",
                    "Manipay", "Chunnakam", "Kopay", "Velanai"},
            {"Kilinochchi", "Kilinochchi", "Paranthan", "Poonakary", "Pallai"},
            {"Mannar", "Mannar", "Nanattan", "Pesalai", "Murunkan", "Adampan"},
            {"Vavuniya", "Vavuniya", "Nedunkeni", "Cheddikulam", "Omanthai"},
            {"Mullaitivu", "Mullaitivu", "Oddusuddan", "Puthukudiyiruppu", "Mankulam"},

            // ---- Eastern ----
            {"Batticaloa", "Batticaloa", "Kattankudy", "Eravur", "Valaichchenai", "Kaluwanchikudy",
                    "Oddamavadi", "Chenkalady"},
            {"Ampara", "Ampara", "Kalmunai", "Sainthamaruthu", "Akkaraipattu", "Pottuvil",
                    "Sammanthurai", "Nintavur", "Addalaichenai", "Arugam Bay"},
            {"Trincomalee", "Trincomalee", "Kinniya", "Mutur", "Kantale", "Nilaveli", "Kuchchaveli"},

            // ---- North Western ----
            {"Kurunegala", "Kurunegala", "Kuliyapitiya", "Narammala", "Pannala", "Wariyapola",
                    "Nikaweratiya", "Melsiripura", "Polgahawela", "Alawwa", "Ibbagamuwa"},
            {"Puttalam", "Puttalam", "Chilaw", "Wennappuwa", "Marawila", "Nattandiya",
                    "Anamaduwa", "Dankotuwa", "Kalpitiya"},

            // ---- North Central ----
            {"Anuradhapura", "Anuradhapura", "Kekirawa", "Medawachchiya", "Thambuttegama",
                    "Eppawala", "Galenbindunuwewa", "Mihintale"},
            {"Polonnaruwa", "Polonnaruwa", "Kaduruwela", "Hingurakgoda", "Medirigiriya",
                    "Dimbulagala", "Manampitiya"},

            // ---- Uva ----
            {"Badulla", "Badulla", "Bandarawela", "Haputale", "Welimada", "Passara",
                    "Mahiyanganaya", "Ella", "Diyatalawa", "Hali-Ela"},
            {"Monaragala", "Monaragala", "Wellawaya", "Bibile", "Buttala", "Medagama", "Siyambalanduwa"},

            // ---- Sabaragamuwa ----
            {"Ratnapura", "Ratnapura", "Embilipitiya", "Balangoda", "Pelmadulla", "Eheliyagoda",
                    "Kuruwita", "Kalawana", "Rakwana"},
            {"Kegalle", "Kegalle", "Mawanella", "Warakapola", "Rambukkana", "Ruwanwella",
                    "Deraniyagala", "Galigamuwa", "Yatiyantota"},
    };

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (districtRepository.count() > 0) {
            log.debug("Location reference data already present; skipping seed.");
            return;
        }

        List<City> cities = new ArrayList<>();
        for (String[] row : DISTRICTS_AND_TOWNS) {
            District district = districtRepository.save(District.builder().name(row[0]).build());
            for (int i = 1; i < row.length; i++) {
                cities.add(City.builder().name(row[i]).districtId(district.getId()).build());
            }
        }
        cityRepository.saveAll(cities);

        log.info("Seeded {} districts and {} cities.", DISTRICTS_AND_TOWNS.length, cities.size());
    }
}
