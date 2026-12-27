package com.miejercito;

/**
 * Edificios del catalogo. El nombre se guarda en la partida.
 * Los marcados como automaticos caben en las parcelas del pueblo (9x9 como mucho).
 */
public enum Building {
    CABIN(Category.HOUSING, "Cabaña", 14, 4, null, false, "Alojamiento para 2 vecinos."),
    HOUSE(Category.HOUSING, "Casa", 30, 10, null, true, "Alojamiento para 2 vecinos, con chimenea."),
    BIG_HOUSE(Category.HOUSING, "Casa de dos plantas", 60, 20, null, false, "Alojamiento para 4 vecinos."),
    MANOR(Category.HOUSING, "Mansión", 100, 60, null, false, "Alojamiento para 6 vecinos. +2 felicidad al día."),

    FARM(Category.WORK, "Granja", 8, 0, CitizenEntity.Job.FARMER, true, "Campos de trigo para el campesino."),
    MILL(Category.WORK, "Molino de viento", 30, 30, null, false, "+10 de comida al día."),
    SAWMILL(Category.WORK, "Aserradero", 16, 6, CitizenEntity.Job.LUMBERJACK, true, "Puesto del leñador."),
    QUARRY(Category.WORK, "Cantera", 10, 14, CitizenEntity.Job.MINER, true, "Puesto del minero."),
    FOUNDRY(Category.WORK, "Fundición", 8, 24, CitizenEntity.Job.SMELTER, true, "Puesto del fundidor."),
    FORGE(Category.WORK, "Armería", 12, 24, CitizenEntity.Job.SMITH, true, "Puesto del armero."),
    FISHERY(Category.WORK, "Lonja de pesca", 18, 8, CitizenEntity.Job.FISHER, true, "Puesto del pescador, con estanque."),
    PASTURE(Category.WORK, "Redil", 24, 0, CitizenEntity.Job.SHEPHERD, true, "Cercado y puesto del pastor."),
    SMOKERY(Category.WORK, "Carnicería", 16, 16, CitizenEntity.Job.BUTCHER, true, "Puesto del carnicero."),
    BAKERY(Category.WORK, "Panadería", 16, 30, CitizenEntity.Job.BAKER, true, "Puesto del panadero."),
    WORKSHOP(Category.WORK, "Taller de obras", 18, 8, CitizenEntity.Job.BUILDER, true, "Puesto del constructor."),
    TAILORY(Category.WORK, "Sastrería", 30, 10, CitizenEntity.Job.TAILOR, true, "Puesto del sastre."),
    ALCHEMY(Category.WORK, "Laboratorio", 14, 30, CitizenEntity.Job.ALCHEMIST, true, "Puesto del alquimista."),
    LODGE(Category.WORK, "Refugio de caza", 28, 12, CitizenEntity.Job.HUNTER, true, "Puesto del cazador."),

    MARKET(Category.TRADE, "Mercado", 34, 8, CitizenEntity.Job.MERCHANT, true, "Puestos de venta. +8 monedas al día."),
    TAVERN(Category.TRADE, "Taberna", 60, 24, null, false, "+3 de felicidad al día."),
    WAREHOUSE(Category.TRADE, "Almacén", 50, 30, null, false, "Cada oficio produce 1 más (hasta 3 almacenes)."),
    BANK(Category.TRADE, "Tesorería", 20, 80, null, false, "+15 monedas al día."),

    WELL(Category.CIVIC, "Plaza con pozo", 4, 24, null, true, "Centro de reunión. +1 felicidad al día."),
    FOUNTAIN(Category.CIVIC, "Fuente", 0, 40, null, false, "+1 de felicidad al día."),
    GARDEN(Category.CIVIC, "Jardín", 16, 8, null, false, "+2 de felicidad al día."),
    TOWN_HALL(Category.CIVIC, "Ayuntamiento", 80, 80, null, false, "+20% de impuestos."),
    TEMPLE(Category.CIVIC, "Templo", 30, 90, null, false, "+3 de felicidad al día."),
    SCHOOL(Category.CIVIC, "Escuela", 45, 20, null, false, "+2 de felicidad al día."),
    LIBRARY(Category.CIVIC, "Biblioteca", 40, 30, CitizenEntity.Job.LIBRARIAN, true, "Puesto del bibliotecario."),
    INFIRMARY(Category.CIVIC, "Enfermería", 24, 14, CitizenEntity.Job.HEALER, true,
            "Puesto del curandero. Cura a quien esté cerca."),
    STABLES(Category.CIVIC, "Establos", 50, 10, null, false, "Al terminarlos recibes un caballo ensillado."),

    TOWER(Category.DEFENSE, "Torre de vigía", 16, 50, null, true, "Marca con brillo a los monstruos cercanos."),
    BARRACKS(Category.DEFENSE, "Cuartel", 50, 50, null, false, "Tus soldados cercanos se regeneran."),
    TRAINING(Category.DEFENSE, "Campo de entrenamiento", 40, 4, null, false,
            "Cada día tus soldados cercanos ganan experiencia."),
    ARTILLERY(Category.DEFENSE, "Batería de artillería", 20, 60, null, false, "+1 arma al día al almacén."),
    WALL(Category.DEFENSE, "Tramo de muralla", 0, 45, null, false, "Muro almenado de 9 bloques. Encadénalos."),
    GATE(Category.DEFENSE, "Puerta de la muralla", 10, 60, null, false, "Entrada fortificada de 9 bloques.");

    public enum Category {
        HOUSING("Vivienda"), WORK("Oficios"), TRADE("Comercio"), CIVIC("Servicios"), DEFENSE("Defensa");

        public final String label;

        Category(String label) { this.label = label; }
    }

    public final Category category;
    public final String label, use;
    public final int wood, stone;
    public final CitizenEntity.Job job;
    public final boolean auto;

    Building(Category category, String label, int wood, int stone, CitizenEntity.Job job, boolean auto, String use) {
        this.category = category;
        this.label = label;
        this.wood = wood;
        this.stone = stone;
        this.job = job;
        this.auto = auto;
        this.use = use;
    }

    /** Vecinos que puede alojar. */
    public int capacity() {
        return switch (this) {
            case CABIN, HOUSE -> 2;
            case BIG_HOUSE -> 4;
            case MANOR -> 6;
            default -> 0;
        };
    }
}
