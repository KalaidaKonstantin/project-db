package com.javarush.kalaida.project;


import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javarush.kalaida.project.dao.CityDAO;
import com.javarush.kalaida.project.dao.CountryDAO;
import com.javarush.kalaida.project.domain.City;
import com.javarush.kalaida.project.domain.Country;
import com.javarush.kalaida.project.domain.CountryLanguage;
import com.javarush.kalaida.project.redis.CityCountry;
import com.javarush.kalaida.project.redis.Language;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisStringCommands;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.cfg.Environment;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class WorldTest {

    private static SessionFactory sessionFactory;
    private static CityDAO cityDAO;
    private static CountryDAO countryDAO;
    private static RedisClient redisClient;
    private static ObjectMapper mapper;
    private static final List<Integer> testIds = List.of(12, 25, 1710, 2359, 55, 2699, 3751, 5, 3241, 1569);

    @BeforeAll
    static void setup() {
        sessionFactory = prepareRelationalDB();
        cityDAO = new CityDAO(sessionFactory);
        countryDAO = new CountryDAO(sessionFactory);
        redisClient = prepareRedisClient();
        mapper = new ObjectMapper();
        List<City> cities = fetchData();
        List<CityCountry> cityCountries = transformData(cities);
        pushToRedis(cityCountries);
    }

    @Test
    void testRedisPerformance() {
        long start = System.currentTimeMillis();

        try(StatefulRedisConnection<String, String> connection = redisClient.connect()){
            RedisStringCommands<String, String> sync = connection.sync();
            for (Integer id : testIds){
            String key = sync.get(String.valueOf(id));
            assertNotNull(key,"Данные города " + id + " не найдены в Redis");
            mapper.readValue(key, CityCountry.class);
            }
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        long duration = System.currentTimeMillis() - start;
        System.out.println("Redis: чтение 10 городов " + duration + " ms");
    }

    // toDo Дописать тест для MySQL!
    @Test
    void testMySqlPerformance() {
        long start = System.currentTimeMillis();
        try(Session session = sessionFactory.getCurrentSession()) {
            session.beginTransaction();
            for(Integer id : testIds) {
                City city = cityDAO.getById(id);
                assertNotNull(city, "Данные города " + id + " не найдены в MySQL");
                Set<CountryLanguage> languages = city.getCountry().getLanguages();
            }
            session.getTransaction().commit();
        }

        long duration = System.currentTimeMillis() - start;
        System.out.println("MySQL: чтение 10 городов " + duration + " ms");

    }



    private static SessionFactory prepareRelationalDB() {
        final SessionFactory sessionFactoryPrep;
        Properties properties = new Properties();
        properties.put(Environment.DIALECT, "org.hibernate.dialect.MySQL8Dialect");
        properties.put(Environment.DRIVER, "com.p6spy.engine.spy.P6SpyDriver");
        properties.put(Environment.URL, "jdbc:p6spy:mysql://localhost:3306/world");
        properties.put(Environment.USER, "root");
        properties.put(Environment.PASS, "root");
        properties.put(Environment.CURRENT_SESSION_CONTEXT_CLASS, "thread");
        properties.put(Environment.HBM2DDL_AUTO, "validate");
        properties.put(Environment.STATEMENT_BATCH_SIZE, "100");

        sessionFactoryPrep = new Configuration()
                .addAnnotatedClass(City.class)
                .addAnnotatedClass(Country.class)
                .addAnnotatedClass(CountryLanguage.class)
                .addProperties(properties)
                .buildSessionFactory();
        return sessionFactoryPrep;
    }

    private static RedisClient prepareRedisClient() {
        RedisClient redisClient = RedisClient.create(RedisURI.create("localhost", 6379));
        try(StatefulRedisConnection<String, String> connection = redisClient.connect()) {
            System.out.println("\nConnected to Redis\n");
        }
        return redisClient;
    }

    private static List<City> fetchData() {
        try(Session session = sessionFactory.getCurrentSession()){
            List<City> allCities = new ArrayList<>();
            session.beginTransaction();
            List<Country> countries = countryDAO.getAll();
            int totalCount = cityDAO.getTotalCount();
            int step = 500;
            for(int i =0; i<totalCount; i+=step){
                allCities.addAll(cityDAO.getItems(i, step));
            }
            session.getTransaction().commit();
            return allCities;
        }
    }

    private static List<CityCountry> transformData(List<City> cities){
        return cities.stream().map(city -> {
            CityCountry res = new CityCountry();
            res.setId(city.getId());
            res.setName(city.getName());
            res.setPopulation(city.getPopulation());
            res.setDistrict(city.getDistrict());

            Country country = city.getCountry();
            res.setAlternativeCountryCode(country.getAltCode());
            res.setContinent(country.getContinent());
            res.setCountryCode(country.getCode());
            res.setCountryName(country.getName());
            res.setCountryPopulation(country.getPopulation());
            res.setCountrySurfaceArea(country.getSurfaceArea());
            Set<CountryLanguage> countryLanguages = country.getLanguages();
            Set<Language> languages = countryLanguages.stream().map(c1->{
                Language language = new Language();
                language.setLanguage(c1.getLanguage());
                language.setOfficial(c1.getOfficial());
                language.setPercentage(c1.getPercentage());
                return language;
            }).collect(Collectors.toSet());
            res.setLanguages(languages);
            return res;
        }).collect(Collectors.toList());
    }

    private static void pushToRedis(List<CityCountry> data) {
        try(StatefulRedisConnection<String, String> connection = redisClient.connect()){
            RedisStringCommands<String, String> sync = connection.sync();
            for(CityCountry cityCountry : data){
                try{
                    sync.set(String.valueOf(cityCountry.getId()), mapper.writeValueAsString(cityCountry));
                } catch(JsonProcessingException e){
                    e.printStackTrace();
                }
            }
        }
    }
}