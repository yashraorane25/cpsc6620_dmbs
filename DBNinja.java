package cpsc4620;

import java.io.IOException;
import java.sql.*;
import java.util.*;

/*
 * This file is where you will implement the methods needed to support this application.
 * You will write the code to retrieve and save information to the database and use that
 * information to build the various objects required by the applicaiton.
 * 
 * The class has several hard coded static variables used for the connection, you will need to
 * change those to your connection information
 * 
 * This class also has static string variables for pickup, delivery and dine-in. 
 * DO NOT change these constant values.
 * 
 * You can add any helper methods you need, but you must implement all the methods
 * in this class and use them to complete the project.  The autograder will rely on
 * these methods being implemented, so do not delete them or alter their method
 * signatures.
 * 
 * Make sure you properly open and close your DB connections in any method that
 * requires access to the DB.
 * Use the connect_to_db below to open your connection in DBConnector.
 * What is opened must be closed!
 */

/*
 * A utility class to help add and retrieve information from the database
 */

public final class DBNinja {
	private static Connection conn;

	// DO NOT change these variables!
	public final static String pickup = "pickup";
	public final static String delivery = "delivery";
	public final static String dine_in = "dinein";

	public final static String size_s = "Small";
	public final static String size_m = "Medium";
	public final static String size_l = "Large";
	public final static String size_xl = "XLarge";

	public final static String crust_thin = "Thin";
	public final static String crust_orig = "Original";
	public final static String crust_pan = "Pan";
	public final static String crust_gf = "Gluten-Free";

	public enum order_state {
		PREPARED,
		DELIVERED,
		PICKEDUP
	}


	private static boolean connect_to_db() throws SQLException, IOException 
	{

		try {
			conn = DBConnector.make_connection();
			return true;
		} catch (SQLException e) {
			return false;
		} catch (IOException e) {
			return false;
		}

	}

	public static void addOrder(Order o) throws SQLException, IOException 
	{
		/*
		 * add code to add the order to the DB. Remember that we're not just
		 * adding the order to the order DB table, but we're also recording
		 * the necessary data for the delivery, dinein, pickup, pizzas, toppings
		 * on pizzas, order discounts and pizza discounts.
		 * 
		 * This is a KEY method as it must store all the data in the Order object
		 * in the database and make sure all the tables are correctly linked.
		 * 
		 * Remember, if the order is for Dine In, there is no customer...
		 * so the cusomter id coming from the Order object will be -1.
		 * 
		 */

        try {
            connect_to_db();
            if(conn != null){
                // 1. Insert into orders table
                String orderSQLQuery = "INSERT INTO ordertable ( customer_CustID, ordertable_OrderType, ordertable_OrderDateTime, ordertable_CustPrice, ordertable_BusPrice, ordertable_IsComplete) VALUES (?, ?, ?, ?, ?, ?)";
                PreparedStatement pst = conn.prepareStatement(orderSQLQuery, Statement.RETURN_GENERATED_KEYS);
                if(o.getCustID() != -1){
                    pst.setInt(1, o.getCustID());
                } else {
                    pst.setObject(1, null);
                }
                pst.setString(2, o.getOrderType());
                pst.setString(3, o.getDate());
                pst.setDouble(4, o.getCustPrice());
                pst.setDouble(5, o.getBusPrice());
                pst.setBoolean(6, o.getIsComplete());
                int rowsAffected = pst.executeUpdate();

                ResultSet generatedKeys = pst.getGeneratedKeys();
                int generatedOrderID = -1;
                if (generatedKeys.next()) {
                    generatedOrderID = generatedKeys.getInt(1);
                } else {
                    throw new SQLException("Failed to retrieve generated OrderID.");
                }
                // 2. Handle order type specific tables
                String orderType = o.getOrderType();
                switch (orderType.toLowerCase()) {
                    case "delivery":
                        DeliveryOrder delivery = (DeliveryOrder) o;
                        String deliverySQL = "INSERT INTO delivery (ordertable_OrderID, delivery_HouseNum, delivery_Street, delivery_City, delivery_State, delivery_Zip, delivery_IsDelivered) VALUES (?, ?, ?, ?, ?, ?, ?)";
                        pst = conn.prepareStatement(deliverySQL);
                        String[] addressParts = delivery.getAddress().split("\t");
                        if (addressParts.length != 5) {
                            throw new SQLException("Invalid address format for delivery order: " + delivery.getAddress());
                        }
                        pst.setInt(1, generatedOrderID);
                        pst.setString(2, addressParts[0]); // House number
                        pst.setString(3, addressParts[1]); // Street
                        pst.setString(4, addressParts[2]); // City
                        pst.setString(5, addressParts[3]); // State
                        pst.setString(6, addressParts[4]); // Zip
                        pst.setBoolean(7, delivery.getIsComplete());
                        pst.executeUpdate();
                        break;
                    case "pickup":
                        String pickupSQL = "INSERT INTO pickup (ordertable_OrderID, pickup_IsPickedUp) VALUES (?, ?)";
                        pst = conn.prepareStatement(pickupSQL);
                        pst.setInt(1, generatedOrderID);
                        pst.setBoolean(2, false);
                        pst.executeUpdate();
                        break;
                    case "dinein":
                        DineinOrder dineIn = (DineinOrder) o;
                        String dineinSQL = "INSERT INTO dinein (ordertable_OrderID, dinein_TableNum) VALUES (?, ?)";
                        pst = conn.prepareStatement(dineinSQL);
                        pst.setInt(1, generatedOrderID);
                        pst.setInt(2, dineIn.getTableNum());
                        pst.executeUpdate();
                        break;
                    default:
                        throw new SQLException("Unknown order type: " + orderType);
                }

                // 3. Add pizzas and their details
                for (Pizza p : o.getPizzaList()) {
                    addPizza(java.sql.Timestamp.valueOf(o.getDate()), generatedOrderID, p);
                }

                // 4. Add order discounts
                for (Discount d : o.getDiscountList()) {
                    try {
                        connect_to_db();
                        String discountSQL = "INSERT INTO order_discount (ordertable_OrderID, discount_DiscountID) VALUES (?, ?)";
                        pst = conn.prepareStatement(discountSQL);
                        pst.setInt(1, generatedOrderID);
                        pst.setInt(2, d.getDiscountID());
                        pst.executeUpdate();
                    } finally {
                        if (conn != null) {
                            conn.close();
                        }
                    }

                }
            }
        } finally {
            if (conn != null) {
                conn.close();
            }
        }

	}

	public static int addPizza(java.util.Date d, int orderID, Pizza p) throws SQLException, IOException
	{
		/*
		 * Add the code needed to insert the pizza into into the database.
		 * Keep in mind you must also add the pizza discounts and toppings 
		 * associated with the pizza.
		 * 
		 * NOTE: there is a Date object passed into this method so that the Order
		 * and ALL its Pizzas can be assigned the same DTS.
		 * 
		 * This method returns the id of the pizza just added.
		 * 
		 */
        try {
            connect_to_db();
            if(conn != null){
                // 1. Insert pizza details
                String pizzaSQLQuery = "INSERT INTO pizza (ordertable_OrderID, pizza_PizzaState, pizza_PizzaDate, pizza_CrustType, pizza_Size, pizza_CustPrice, pizza_BusPrice) VALUES (?, ?, ?, ?, ?, ?, ?)";
                PreparedStatement pst = conn.prepareStatement(pizzaSQLQuery, Statement.RETURN_GENERATED_KEYS);
                pst.setInt(1, orderID);
                pst.setString(2, p.getPizzaState());
                pst.setString(3, p.getPizzaDate());
                pst.setString(4, p.getCrustType());
                pst.setString(5, p.getSize());
                pst.setDouble(6, p.getCustPrice());
                pst.setDouble(7, p.getBusPrice());
                pst.executeUpdate();

                ResultSet generatedKeys = pst.getGeneratedKeys();
                int generatedPizzaID = -1;
                if (generatedKeys.next()) {
                    generatedPizzaID = generatedKeys.getInt(1); // Retrieve the generated key
                } else {
                    throw new SQLException("Failed to retrieve generated OrderID.");
                }

                // 2. Add toppings for this pizza
                for (Topping t : p.getToppings()) {
                    String size = p.getSize();
                    boolean isDouble = t.getDoubled();
                    try {
                        connect_to_db();
                        if(conn != null){
                            String toppingSQL = "INSERT INTO pizza_topping (pizza_PizzaID, topping_TopID, pizza_topping_IsDouble) VALUES (?, ?, ?)";
                            pst = conn.prepareStatement(toppingSQL);
                            pst.setInt(1, generatedPizzaID);
                            pst.setInt(2, t.getTopID());
                            pst.setBoolean(3, isDouble);
                            pst.executeUpdate();

                        }
                    } finally {
                        if (conn != null) {
                            conn.close();
                        }
                    }
                    double toppingAmt = 0;
                    Topping topping = findToppingByName(t.getTopName());
                    switch (size){
                        case "Large":
                            toppingAmt = topping.getLgAMT();
                            break;
                        case "Medium":
                            toppingAmt = topping.getMedAMT();
                            break;
                        case "Small":
                            toppingAmt = topping.getSmallAMT();
                            break;
                        case "XLarge":
                            toppingAmt = topping.getXLAMT();
                            break;
                        default:
                            toppingAmt = 1;
                    }
                    double qty = Math.ceil(toppingAmt) * (isDouble ? -2 : -1);
                    addToInventory(t.getTopID(), qty);
                }

                // 3. Add pizza discounts
                for (Discount di : p.getDiscounts()) {
                    try {
                        connect_to_db();
                        if(conn != null){
                            String discountSQL = "INSERT INTO pizza_discount (pizza_PizzaID, discount_DiscountID) VALUES (?, ?)";
                            pst = conn.prepareStatement(discountSQL);
                            pst.setInt(1, generatedPizzaID);
                            pst.setInt(2, di.getDiscountID());
                            pst.executeUpdate();
                        }
                    } finally {
                        if (conn != null) {
                            conn.close();
                        }
                    }

                }
            }
        } finally {
            if(conn != null){
                conn.close();
            }
        }
        return p.getPizzaID();
	}
	
	public static int addCustomer(Customer c) throws SQLException, IOException
	 {
		/*
		 * This method adds a new customer to the database.
		 * 
		 */
         int generatedCustID = -1;
         try {
             connect_to_db();
             if(conn != null) {
                 String addCustQuery = "INSERT INTO customer (customer_FName, customer_LName, customer_PhoneNum) VALUES ( ?, ?, ?)";
                 PreparedStatement pst = conn.prepareStatement(addCustQuery, Statement.RETURN_GENERATED_KEYS);
                 pst.setString(1, c.getFName());
                 pst.setString(2, c.getLName());
                 pst.setString(3, c.getPhone());
                 pst.executeUpdate();
                 ResultSet generatedKeys = pst.getGeneratedKeys();

                 if (generatedKeys.next()) {
                     generatedCustID = generatedKeys.getInt(1); // Retrieve the generated key
                 } else {
                     throw new SQLException("Failed to retrieve generated OrderID.");
                 }

             }
         } finally {
             if (conn != null) {
                 conn.close();
             }
         }
//		return -1;
         return generatedCustID;

	}

	public static void completeOrder(int OrderID, order_state newState ) throws SQLException, IOException
	{
		/*
		 * Mark that order as complete in the database.
		 * Note: if an order is complete, this means all the pizzas are complete as well.
		 * However, it does not mean that the order has been delivered or picked up!
		 *
		 * For newState = PREPARED: mark the order and all associated pizza's as completed
		 * For newState = DELIVERED: mark the delivery status
		 * FOR newState = PICKEDUP: mark the pickup status
		 * 
		 */
        try {
            connect_to_db();
            if (conn != null) {

                PreparedStatement pstOrder = null;
                PreparedStatement pstPizza = null;
                PreparedStatement pstDelivery = null;
                PreparedStatement pstPickup = null;

                switch (newState) {
                    case PREPARED:
                        // Mark the order as complete
                        String orderSQLQuery = "UPDATE ordertable SET ordertable_IsComplete = 1 WHERE ordertable_OrderID = ?";
                        pstOrder = conn.prepareStatement(orderSQLQuery);
                        pstOrder.setInt(1, OrderID);
                        pstOrder.executeUpdate();

                        // Mark all pizzas in the order as complete
                        String pizzaQuery = "UPDATE pizza SET pizza_PizzaState = 'Completed' WHERE ordertable_OrderID = ?";
                        pstPizza = conn.prepareStatement(pizzaQuery);
                        pstPizza.setInt(1, OrderID);
                        pstPizza.executeUpdate();
                        break;
                    case DELIVERED:
                        // Update delivery status
                        String deliveryQuery = "UPDATE delivery SET delivery_IsDelivered = true WHERE ordertable_OrderID = ?";
                        pstDelivery = conn.prepareStatement(deliveryQuery);
                        pstDelivery.setInt(1, OrderID);
                        pstDelivery.executeUpdate();
                        break;
                    case PICKEDUP:
                        // Update pickup status
                        String pickupSQL = "UPDATE pickup SET pickup_IsPickedUp = 1 WHERE ordertable_OrderID = ?";
                        pstPickup = conn.prepareStatement(pickupSQL);
                        pstPickup.setInt(1, OrderID);
                        pstPickup.executeUpdate();
                        break;
                    default:
                        throw new IllegalArgumentException("Invalid order state: " + newState);
                }
            }
        } finally {
            conn.close();
        }


	}


	public static ArrayList<Order> getOrders(int status) throws SQLException, IOException
	 {
	/*
	 * Return an ArrayList of orders.
	 * 	status   == 1 => return a list of open (ie oder is not completed)
	 *           == 2 => return a list of completed orders (ie order is complete)
	 *           == 3 => return a list of all the orders
	 * Remember that in Java, we account for supertypes and subtypes
	 * which means that when we create an arrayList of orders, that really
	 * means we have an arrayList of dineinOrders, deliveryOrders, and pickupOrders.
	 *
	 * You must fully populate the Order object, this includes order discounts,
	 * and pizzas along with the toppings and discounts associated with them.
	 * 
	 * Don't forget to order the data according to their order sequence, ie, order 1, order 2, etc.
	 *
	 */
         ArrayList<Order> orders = new ArrayList<>();

         try {
             //System.out.println("Printing status: "+ status);
             connect_to_db();
             if (conn != null) {
                 String orderQuery = "SELECT ordertable_OrderID, customer_CustID, ordertable_OrderType, ordertable_OrderDateTime, ROUND(ordertable_CustPrice,2) AS ordertable_CustPrice, ROUND(ordertable_BusPrice, 2) AS ordertable_BusPrice, ordertable_IsComplete FROM ordertable WHERE " +
                         "CASE " +
                         "WHEN ? = 1 THEN ordertable_IsComplete = 0 " +
                         "WHEN ? = 2 THEN ordertable_IsComplete = 1 " +
                         "ELSE 1=1 " +
                         "END " +
                         "ORDER BY ordertable_OrderID";
                 PreparedStatement pst = conn.prepareStatement(orderQuery);
                 pst.setInt(1, status);
                 pst.setInt(2, status);
                 ResultSet rs = pst.executeQuery();

                 while (rs.next()) {
                     int orderId = rs.getInt("ordertable_OrderID");
                     int custId = rs.getInt("customer_CustID");
                     String orderType = rs.getString("ordertable_OrderType");
                     String date = rs.getString("ordertable_OrderDateTime");
                     double custPrice = rs.getDouble("ordertable_CustPrice");
                     double busPrice = rs.getDouble("ordertable_BusPrice");
                     boolean isComplete = rs.getBoolean("ordertable_IsComplete");

                     Order order = null;

                     // Create appropriate order type based on orderType
                     switch (orderType) {
                         case "delivery":
                             try {
                                 connect_to_db();
                                 String queryDel = "SELECT * FROM delivery WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstDel = conn.prepareStatement(queryDel);
                                 pstDel.setInt(1, orderId);
                                 ResultSet rsDel = pstDel.executeQuery();
                                 if(rsDel.next()) {
                                     String HouseNum = rsDel.getString("delivery_HouseNum");
                                     String Street = rsDel.getString("delivery_Street");
                                     String City = rsDel.getString("delivery_City");
                                     String State = rsDel.getString("delivery_State");
                                     String Zip = rsDel.getString("delivery_Zip");
                                     boolean isDelivered = rsDel.getBoolean("delivery_IsDelivered");
                                     String address = HouseNum + "\t" + Street + "\t" + City + "\t" + State + "\t" + Zip;
                                     order =
                                             new DeliveryOrder(orderId, custId, date, custPrice, busPrice, isComplete, isDelivered, address);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }
                             break;

                         case "dinein":
                             try {
                                 connect_to_db();
                                 String dineInQuery = "SELECT * FROM dinein WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstDinein = conn.prepareStatement(dineInQuery);
                                 pstDinein.setInt(1, orderId);
                                 ResultSet rsDinein = pstDinein.executeQuery();
                                 if(rsDinein.next()) {
                                     int tableNum = rsDinein.getInt("dinein_TableNum");
                                     order =
                                             new DineinOrder(orderId, custId, date, custPrice, busPrice, isComplete, tableNum);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }
                             break;

                         case "pickup":
                             try {
                                 connect_to_db();
                                 String pickupQuery = "SELECT * FROM pickup WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstPickup = conn.prepareStatement(pickupQuery);
                                 pstPickup.setInt(1, orderId);
                                 ResultSet rsPickup = pstPickup.executeQuery();
                                 if(rsPickup.next()) {
                                     boolean isPickedUp = rsPickup.getBoolean("pickup_IsPickedUp");
                                     order =
                                             new PickupOrder(orderId, custId, date, custPrice, busPrice,isPickedUp,isComplete);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }

                             break;
                     }

                     if (order != null) {
                         // Add pizzas to the order
                         ArrayList<Pizza> pizzas = getPizzas(order);
                         order.setPizzaList(pizzas);

                         // Add discounts to the order
                         ArrayList<Discount> discounts = getDiscounts(order);
                         order.setDiscountList(discounts);

                         orders.add(order);
                     }
                 }
             }
         } finally {
             // Only try to close if connection exists
             if (conn != null) {
                 conn.close();
             }
         }

         return orders;
	}

	public static Order getLastOrder() throws SQLException, IOException
	{
		/*
		 * Query the database for the LAST order added
		 * then return an Order object for that order.
		 * NOTE...there will ALWAYS be a "last order"!
		 */
		 //return null;

        Order order = null;
        try {
            connect_to_db();
            if (conn != null) {
                String orderQuery = "SELECT * FROM ordertable ORDER BY ordertable_OrderID DESC LIMIT 1;";
                PreparedStatement pst = conn.prepareStatement(orderQuery);
                ResultSet rs = pst.executeQuery();

                if (rs.next()) {
                    int orderId = rs.getInt("ordertable_OrderID");
                    int custId = rs.getInt("customer_CustID");
                    String orderType = rs.getString("ordertable_OrderType");
                    String date = rs.getString("ordertable_OrderDateTime");
                    int custPrice = rs.getInt("ordertable_CustPrice");
                    int busPrice = rs.getInt("ordertable_BusPrice");
                    boolean isComplete = rs.getBoolean("ordertable_IsComplete");
                    order = new Order(orderId, custId, orderType, date, custPrice, busPrice, isComplete);
                    switch (orderType) {
                        case "delivery":
                            try {
                                connect_to_db();
                                String delQuery = "SELECT * FROM delivery WHERE ordertable_OrderID = ?";
                                PreparedStatement pstDel = conn.prepareStatement(delQuery);
                                pstDel.setInt(1, orderId);
                                ResultSet rsDel = pstDel.executeQuery();
                                if(rsDel.next()) {
                                    String HouseNum = rsDel.getString("delivery_HouseNum");
                                    String Street = rsDel.getString("delivery_Street");
                                    String City = rsDel.getString("delivery_City");
                                    String State = rsDel.getString("delivery_State");
                                    String Zip = rsDel.getString("delivery_Zip");
                                    boolean isDelivered = rsDel.getBoolean("delivery_IsDelivered");
                                    String address = HouseNum + "\t" + Street + "\t" + City + "\t" + State + "\t" + Zip;
                                    order =
                                            new DeliveryOrder(orderId, custId, date, custPrice, busPrice, isComplete, isDelivered, address);
                                }
                            } finally {
                                if(conn != null){
                                    conn.close();
                                }
                            }
                            break;

                        case "dinein":
                            try {
                                connect_to_db();
                                String dineInQuery = "SELECT * FROM dinein WHERE ordertable_OrderID = ?";
                                PreparedStatement pstDinein = conn.prepareStatement(dineInQuery);
                                pstDinein.setInt(1, orderId);
                                ResultSet rsDinein = pstDinein.executeQuery();
                                if(rsDinein.next()) {
                                    int tableNum = rsDinein.getInt("dinein_TableNum");
                                    order =
                                            new DineinOrder(orderId, custId, date, custPrice, busPrice, isComplete, tableNum);
                                }
                            } finally {
                                if(conn != null){
                                    conn.close();
                                }
                            }
                            break;

                        case "pickup":
                            try {
                                connect_to_db();
                                String pickupQuery = "SELECT * FROM pickup WHERE ordertable_OrderID = ?";
                                PreparedStatement pstPickup = conn.prepareStatement(pickupQuery);
                                pstPickup.setInt(1, orderId);
                                ResultSet rsPickup = pstPickup.executeQuery();
                                if(rsPickup.next()) {
                                    boolean isPickedUp = rsPickup.getBoolean("pickup_IsPickedUp");
                                    order =
                                            new PickupOrder(orderId, custId, date, custPrice, busPrice, isComplete, isPickedUp);
                                }
                            } finally {
                                if(conn != null){
                                    conn.close();
                                }
                            }

                            break;
                    }
                    // Add pizzas to the order
                    ArrayList<Pizza> pizzas = getPizzas(order);
                    order.setPizzaList(pizzas);

                    // Add discounts to the order
                    ArrayList<Discount> discounts = getDiscounts(order);
                    order.setDiscountList(discounts);
                }
            }
        } finally {
            if (conn != null) {
                conn.close();
            }
        }
        return order;
	}

	public static ArrayList<Order> getOrdersByDate(String date) throws SQLException, IOException
	 {
		/*
		 * Query the database for ALL the orders placed on a specific date
		 * and return a list of those orders.
		 *  
		 */
         ArrayList<Order> orders = new ArrayList<>();
         try {
             connect_to_db();
             if (conn != null) {
                 String orderQuery = "SELECT * FROM ordertable WHERE DATE(ordertable_OrderDateTime) = ?";
                 PreparedStatement pst = conn.prepareStatement(orderQuery);
                 pst.setString(1, date);
                 ResultSet rs = pst.executeQuery();
                 while (rs.next()) {
                     int orderId = rs.getInt("ordertable_OrderID");
                     int custId = rs.getInt("customer_CustID");
                     String orderType = rs.getString("ordertable_OrderType");
                     String orderDateTime = rs.getString("ordertable_OrderDateTime");
                     double custPrice = rs.getDouble("ordertable_CustPrice");
                     double busPrice = rs.getDouble("ordertable_BusPrice");
                     boolean isComplete = rs.getBoolean("ordertable_IsComplete");

                     Order order = new Order(orderId, custId, orderType, orderDateTime, custPrice, busPrice, isComplete);
                     switch (orderType) {
                         case "delivery":
                             try {
                                 connect_to_db();
                                 String delQuery = "SELECT * FROM delivery WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstDel = conn.prepareStatement(delQuery);
                                 pstDel.setInt(1, orderId);
                                 ResultSet rsDel = pstDel.executeQuery();
                                 if(rsDel.next()) {
                                     String HouseNum = rsDel.getString("delivery_HouseNum");
                                     String Street = rsDel.getString("delivery_Street");
                                     String City = rsDel.getString("delivery_City");
                                     String State = rsDel.getString("delivery_State");
                                     String Zip = rsDel.getString("delivery_Zip");
                                     boolean isDelivered = rsDel.getBoolean("delivery_IsDelivered");
                                     String address = HouseNum + "\t" + Street + "\t" + City + "\t" + State + "\t" + Zip;
                                     order =
                                             new DeliveryOrder(orderId, custId, date, custPrice, busPrice, isComplete, isDelivered, address);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }
                             break;

                         case "dinein":
                             try {
                                 connect_to_db();
                                 String dineInQuery = "SELECT * FROM dinein WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstDinein = conn.prepareStatement(dineInQuery);
                                 pstDinein.setInt(1, orderId);
                                 ResultSet rsDinein = pstDinein.executeQuery();
                                 if(rsDinein.next()) {
                                     int tableNum = rsDinein.getInt("dinein_TableNum");
                                     order =
                                             new DineinOrder(orderId, custId, date, custPrice, busPrice, isComplete, tableNum);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }
                             break;

                         case "pickup":
                             try {
                                 connect_to_db();
                                 String pickupQuery = "SELECT * FROM pickup WHERE ordertable_OrderID = ?";
                                 PreparedStatement pstPickup = conn.prepareStatement(pickupQuery);
                                 pstPickup.setInt(1, orderId);
                                 ResultSet rsPickup = pstPickup.executeQuery();
                                 if(rsPickup.next()) {
                                     boolean isPickedUp = rsPickup.getBoolean("pickup_IsPickedUp");
                                     order =
                                             new PickupOrder(orderId, custId, date, custPrice, busPrice, isComplete, isPickedUp);
                                 }
                             } finally {
                                 if(conn != null){
                                     conn.close();
                                 }
                             }

                             break;
                     }
                     ArrayList<Pizza> pizzas = getPizzas(order);
                     order.setPizzaList(pizzas);

                     // Add discounts to the order
                     ArrayList<Discount> discounts = getDiscounts(order);
                     order.setDiscountList(discounts);
                     orders.add(order);
                 }
             }
         } finally {
             if (conn != null) {
                 conn.close();
             }
         }
         return orders;
	}
		
	public static ArrayList<Discount> getDiscountList() throws SQLException, IOException {
        /*
         * Query the database for all the available discounts and
         * return them in an arrayList of discounts ordered by discount name.
         *
         */
        //return  null;
        ArrayList<Discount> discountsList = new ArrayList<>();
        if(connect_to_db()) {  // Check if connection is successful
            String discountsQuery = "SELECT * FROM discount ORDER BY discount_DiscountName";
            Statement statement = conn.createStatement();
            ResultSet rs = statement.executeQuery(discountsQuery);
            while (rs.next()){
                int ID = rs.getInt("discount_DiscountID");
                String discountName = rs.getString("discount_DiscountName");
                float amt = rs.getFloat("discount_Amount");
                boolean isPercent = rs.getBoolean("discount_IsPercent");
                Discount dis = new Discount(ID, discountName, amt, isPercent);
                discountsList.add(dis);
            }
            conn.close();
        }
        return discountsList;
    }

	public static Discount findDiscountByName(String name) throws SQLException, IOException 
	{
		/*
		 * Query the database for a discount using it's name.
		 * If found, then return an OrderDiscount object for the discount.
		 * If it's not found....then return null
		 *  
		 */
        Discount discount = null;
        try {
            connect_to_db();
            if (conn != null) {
                String discountQuery = "SELECT * FROM discount WHERE discount_DiscountName = ?";
                PreparedStatement pst = conn.prepareStatement(discountQuery);
                pst.setString(1, name);
                ResultSet rs = pst.executeQuery();
                if (rs.next()) {
                    int ID = rs.getInt("discount_DiscountID");
                    String discountName = rs.getString("discount_DiscountName");
                    float amt = rs.getFloat("discount_Amount");
                    boolean isPercent = rs.getBoolean("discount_IsPercent");
                    discount = new Discount(ID, discountName, amt, isPercent);
                }
            }
        } finally {
            if (conn != null) {
                conn.close();
            }
        }
        return discount;
	}


	public static ArrayList<Customer> getCustomerList() throws SQLException, IOException 
	{
		/*
		 * Query the data for all the customers and return an arrayList of all the customers. 
		 * Don't forget to order the data coming from the database appropriately.
		 * 
		*/
        ArrayList<Customer> customerList = new ArrayList<>();
        connect_to_db();

        if(connect_to_db()) {
            String custListQuery = "SELECT * FROM customer ORDER BY customer_LName";
            Statement statement = conn.createStatement();
            ResultSet rs = statement.executeQuery(custListQuery);
//			System.out.println(rs);
            while (rs.next()) {
                int id = rs.getInt("customer_CustID");
                String fName = rs.getString("customer_FName");
                String lName = rs.getString("customer_LName");
                String phone = rs.getString("customer_PhoneNum");
                Customer customer = new Customer(id, fName, lName, phone);
                customerList.add(customer);
            }
            conn.close();
        }
        return customerList;

	}

	public static Customer findCustomerByPhone(String phoneNumber)  throws SQLException, IOException 
	{
		/*
		 * Query the database for a customer using a phone number.
		 * If found, then return a Customer object for the customer.
		 * If it's not found....then return null
		 *  
		 */
		 //return null;
        Customer customer = null;
        try {
            connect_to_db();
            if (conn != null) {
                String custQuery = "SELECT * FROM customer WHERE customer_PhoneNum = ?";
                PreparedStatement pst = conn.prepareStatement(custQuery);
                pst.setString(1, phoneNumber);
                ResultSet rs = pst.executeQuery();
                if (rs.next()) {
                    int id = rs.getInt("customer_CustID");
                    String fName = rs.getString("customer_FName");
                    String lName = rs.getString("customer_LName");
                    String phone = rs.getString("customer_PhoneNum");
                    customer = new Customer(id, fName, lName, phone);
                }
            }
        } finally {
            if (conn != null) {
                conn.close();
            }
        }
        return customer;
	}

	public static String getCustomerName(int CustID) throws SQLException, IOException 
	{
		/*
		 * COMPLETED...WORKING Example!
		 * 
		 * This is a helper method to fetch and format the name of a customer
		 * based on a customer ID. This is an example of how to interact with
		 * your database from Java.  
		 * 
		 * Notice how the connection to the DB made at the start of the 
		 *
		 */

		 connect_to_db();

		/* 
		 * an example query using a constructed string...
		 * remember, this style of query construction could be subject to sql injection attacks!
		 * 
		 */
		String cname1 = "";
		String cname2 = "";
		String query = "Select customer_FName, customer_LName From customer WHERE customer_CustID=" + CustID + ";";
		Statement stmt = conn.createStatement();
		ResultSet rset = stmt.executeQuery(query);
		
		while(rset.next())
		{
			cname1 = rset.getString(1) + " " + rset.getString(2); 
		}

		/* 
		* an BETTER example of the same query using a prepared statement...
		* with exception handling
		* 
		*/
		try {
			PreparedStatement os;
			ResultSet rset2;
			String query2;
			query2 = "Select customer_FName, customer_LName From customer WHERE customer_CustID=?;";
			os = conn.prepareStatement(query2);
			os.setInt(1, CustID);
			rset2 = os.executeQuery();
			while(rset2.next())
			{
				cname2 = rset2.getString("customer_FName") + " " + rset2.getString("customer_LName"); // note the use of field names in the getSting methods
			}
		} catch (SQLException e) {
			e.printStackTrace();
			// process the error or re-raise the exception to a higher level
		}

		conn.close();

		return cname1;
		// OR
		// return cname2;

	}


	public static ArrayList<Topping> getToppingList() throws SQLException, IOException 
	{
		/*
		 * Query the database for the aviable toppings and 
		 * return an arrayList of all the available toppings. 
		 * Don't forget to order the data coming from the database appropriately.
		 * 
		 */
		//return null;
        ArrayList<Topping> toppingsList = new ArrayList<>();

        // First check if we can connect to the database
        if(!connect_to_db()) {
            return toppingsList;  // Return empty list if connection fails
        }

        try {
            String toppingsQuery = "SELECT topping_TopID, topping_TopName, topping_SmallAMT, topping_MedAMT, topping_LgAMT, topping_XLAMT, topping_CustPrice, topping_BusPrice, topping_MinINVT, topping_CurINVT FROM topping ORDER BY topping_TopName";
            PreparedStatement pst = conn.prepareStatement(toppingsQuery);
            ResultSet rs = pst.executeQuery();

            while(rs.next()) {
                int id = rs.getInt("topping_TopID");
                String topName = rs.getString("topping_TopName");
                float smallAMT = rs.getFloat("topping_SmallAMT");
                float medAMT = rs.getFloat("topping_MedAMT");
                float largeAMT = rs.getFloat("topping_LgAMT");
                float xlAMT = rs.getFloat("topping_XLAMT");
                float custPrice = rs.getFloat("topping_CustPrice");
                float busPrice = rs.getFloat("topping_BusPrice");
                int minINVT = rs.getInt("topping_MinINVT");
                int curINVT = rs.getInt("topping_CurINVT");

                Topping topping = new Topping(id, topName, smallAMT, medAMT, largeAMT, xlAMT, custPrice, busPrice, minINVT, curINVT);
                toppingsList.add(topping);
            }
        } finally {
            // Make sure we close the connection in a finally block
            if(conn != null) {
                try {
                    conn.close();
                } catch(SQLException e) {
                    System.err.println("Error closing database connection: " + e.getMessage());
                }
            }
        }

        return toppingsList;
	}

	public static Topping findToppingByName(String name) throws SQLException, IOException 
	{
		/*
		 * Query the database for the topping using it's name.
		 * If found, then return a Topping object for the topping.
		 * If it's not found....then return null
		 *  
		 */
		 //return null;
        Topping topping = null;
        try {
            connect_to_db();
            if(conn != null) {
                String toppingQuery = "SELECT topping_TopID, topping_TopName, topping_SmallAMT, topping_MedAMT, topping_LgAMT, topping_XLAMT, ROUND(topping_CustPrice, 2) AS topping_CustPrice, ROUND(topping_BusPrice,2 ) AS topping_BusPrice, topping_MinINVT, topping_CurINVT FROM topping WHERE topping_TopName = ?";
                PreparedStatement pst = conn.prepareStatement(toppingQuery);
                pst.setString(1, name);
                ResultSet rs = pst.executeQuery();
                while(rs.next()) {
                    int id = rs.getInt("topping_TopID");
                    String topName = rs.getString("topping_TopName");
                    float smallAMT = rs.getFloat("topping_SmallAMT");
                    float medAMT = rs.getFloat("topping_MedAMT");
                    float largeAMT = rs.getFloat("topping_LgAMT");
                    float xlAMT = rs.getFloat("topping_XLAMT");
                    double custPrice = rs.getDouble("topping_CustPrice");
                    double busPrice = rs.getDouble("topping_BusPrice");
                    int minINVT = rs.getInt("topping_MinINVT");
                    int curINVT = rs.getInt("topping_CurINVT");

                    topping = new Topping(id, topName, smallAMT, medAMT, largeAMT, xlAMT, custPrice, busPrice, minINVT, curINVT);
                }
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
        return topping;
	}

	public static ArrayList<Topping> getToppingsOnPizza(Pizza p) throws SQLException, IOException 
	{
		/* 
		 * This method builds an ArrayList of the toppings ON a pizza.
		 * The list can then be added to the Pizza object elsewhere in the
		 */

		//return null;
        ArrayList<Topping> toppings = new ArrayList<>();
        try{
            connect_to_db();
            if(conn != null) {
                String toppingQuery = "SELECT t.*, pt.pizza_topping_IsDouble " +
                        "FROM pizza_topping pt " +
                        "JOIN topping t ON pt.topping_TopID = t.topping_TopID " +
                        "WHERE pt.pizza_PizzaID = ?";
                PreparedStatement pst = conn.prepareStatement(toppingQuery);
                pst.setInt(1, p.getPizzaID());
                ResultSet rs = pst.executeQuery();
                while(rs.next()) {
                    int topID = rs.getInt("topping_TopID");
                    String topName = rs.getString("topping_TopName");
                    double smallAMT = rs.getDouble("topping_SmallAMT");
                    double medAMT = rs.getDouble("topping_MedAMT");
                    double lgAMT = rs.getDouble("topping_LgAMT");
                    double xlAMT = rs.getDouble("topping_XLAMT");
                    double custPrice = rs.getDouble("topping_CustPrice");
                    double busPrice = rs.getDouble("topping_BusPrice");
                    int minINVT = rs.getInt("topping_MinINVT");
                    int curINVT = rs.getInt("topping_CurINVT");
                    boolean isDouble = rs.getInt("pizza_topping_IsDouble") == 1;
                    // Create a Topping object and set if it's doubled
                    Topping topping = new Topping(topID, topName, smallAMT, medAMT, lgAMT, xlAMT, custPrice, busPrice, minINVT, curINVT);
                    topping.setDoubled(isDouble);
                    toppings.add(topping);
                }
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
        return toppings;
	}

	public static void addToInventory(int toppingID, double quantity) throws SQLException, IOException 
	{
		/*
		 * Updates the quantity of the topping in the database by the amount specified.
		 * 
		 * */
        try{
            connect_to_db();
            if(conn != null) {
                String updateQuery = "UPDATE topping SET topping_CurINVT = topping_CurINVT + ? WHERE topping_TopID = ?";
                PreparedStatement pst = conn.prepareStatement(updateQuery);
                pst.setDouble(1, quantity);
                pst.setInt(2, toppingID);
                pst.executeUpdate();
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
	}
	
	
	public static ArrayList<Pizza> getPizzas(Order o) throws SQLException, IOException 
	{
		/*
		 * Build an ArrayList of all the Pizzas associated with the Order.
		 * 
		 */
		//return null;

        connect_to_db();
        ArrayList<Pizza> pizzasList = new ArrayList<>();

        try {
            String pizzaQuery = "SELECT pizza_PizzaID, pizza_Size, pizza_CrustType, pizza_PizzaState, pizza_PizzaDate, ROUND(pizza_CustPrice, 2) AS pizza_CustPrice, ROUND(pizza_BusPrice, 2) AS pizza_BusPrice, ordertable_OrderID FROM pizza WHERE ordertable_OrderID = ? ORDER BY pizza_PizzaID";
            PreparedStatement pst = conn.prepareStatement(pizzaQuery);
            pst.setInt(1, o.getOrderID());
            ResultSet rs = pst.executeQuery();

            while(rs.next()) {
                int pizzaID = rs.getInt("pizza_PizzaID");
                String size = rs.getString("pizza_Size");
                String crustType = rs.getString("pizza_CrustType");
                String pizzaState = rs.getString("pizza_PizzaState");
                String pizzaDate = rs.getString("pizza_PizzaDate");
                double custPrice = rs.getDouble("pizza_CustPrice");
                double busPrice = rs.getDouble("pizza_BusPrice");

                Pizza pizza = new Pizza(pizzaID, size, crustType, o.getOrderID(),
                        pizzaState, pizzaDate, custPrice, busPrice);

                // Add toppings to the pizza
                ArrayList<Topping> toppings = getToppingsOnPizza(pizza);

                pizza.setToppings(toppings);

                // Add discounts to the pizza
                ArrayList<Discount> discounts = getDiscounts(pizza);

                pizza.setDiscounts(discounts);

                pizzasList.add(pizza);
            }

            return pizzasList;

        } finally {
            conn.close();
        }
//		return null;
	}

	public static ArrayList<Discount> getDiscounts(Order o) throws SQLException, IOException 
	{
		/* 
		 * Build an array list of all the Discounts associted with the Order.
		 * 
		 */

		//return null;
        ArrayList<Discount> discountsList = new ArrayList<>();

        try {
            connect_to_db();
            if(conn != null) {
                String query = "SELECT d.* FROM discount d " +
                        "JOIN order_discount od ON d.discount_DiscountID = od.discount_DiscountID " +
                        "WHERE od.ordertable_OrderID = ? " +
                        "ORDER BY d.discount_DiscountID";

                PreparedStatement pst = conn.prepareStatement(query);
                pst.setInt(1, o.getOrderID());
                ResultSet rs = pst.executeQuery();

                while (rs.next()) {
                    int discountId = rs.getInt("discount_DiscountID");
                    String discountName = rs.getString("discount_DiscountName");
                    float amount = rs.getFloat("discount_Amount");
                    boolean isPercent = rs.getBoolean("discount_IsPercent");

                    Discount discount = new Discount(discountId, discountName, amount, isPercent);
                    discountsList.add(discount);
                }
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
        return discountsList;

	}

	public static ArrayList<Discount> getDiscounts(Pizza p) throws SQLException, IOException 
	{
		/* 
		 * Build an array list of all the Discounts associted with the Pizza.
		 * 
		 */
	
		//return null;
        ArrayList<Discount> discountsList = new ArrayList<>();
        try {
            connect_to_db();
            String query = "SELECT d.* " +
                    "FROM pizza_discount pd " +
                    "JOIN discount d ON pd.discount_DiscountID = d.discount_DiscountID " +
                    "WHERE pd.pizza_PizzaID = ?";
            PreparedStatement pst = conn.prepareStatement(query);
            pst.setInt(1, p.getPizzaID());
            ResultSet rs = pst.executeQuery();
            while(rs.next()) {
                int discountID = rs.getInt("discount_DiscountID");
                String discountName = rs.getString("discount_DiscountName");
                float amount = rs.getFloat("discount_Amount");
                boolean isPercent = rs.getBoolean("discount_IsPercent");
                Discount discount = new Discount(discountID, discountName, amount, isPercent);
                discountsList.add(discount);
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
        return discountsList;

	}

	public static double getBaseCustPrice(String size, String crust) throws SQLException, IOException 
	{
		/* 
		 * Query the database fro the base customer price for that size and crust pizza.
		 * 
		*/
		//return 0.0;
        double baseCustPrice = 0.0;
//		System.out.println("Size: " + size);
//		System.out.println("Crust: " + crust);
        try {
            connect_to_db();
            if(conn != null) {
                String basePriceQuery = "SELECT baseprice_CustPrice FROM baseprice WHERE baseprice_Size = ? AND baseprice_CrustType = ?";
                PreparedStatement pst = conn.prepareStatement(basePriceQuery);
                pst.setString(1, size);
                pst.setString(2, crust);
                ResultSet rs = pst.executeQuery();
                if (rs.next()) {
                    baseCustPrice =  rs.getDouble("baseprice_CustPrice");
                }
            }
        }finally {
            if(conn != null) {
                conn.close();
            }
        }
        return baseCustPrice;
	}

	public static double getBaseBusPrice(String size, String crust) throws SQLException, IOException 
	{
		/* 
		 * Query the database fro the base business price for that size and crust pizza.
		 * 
		*/
		//return 0.0;
        double baseBusPrice = 0.0;
        try {
            connect_to_db();
            if(conn != null) {
                String basePriceQuery = "SELECT baseprice_BusPrice FROM baseprice WHERE baseprice_Size = ? AND baseprice_CrustType = ?";
                PreparedStatement pst = conn.prepareStatement(basePriceQuery);
                pst.setString(1, size);
                pst.setString(2, crust);
                ResultSet rs = pst.executeQuery();
                if (rs.next()) {
                    baseBusPrice = rs.getDouble("baseprice_BusPrice");
                }
            }
        }finally {
            if(conn != null) {
                conn.close();
            }
        }
        return baseBusPrice;
	}

	
	public static void printToppingReport() throws SQLException, IOException
	{
		/*
		 * Prints the ToppingPopularity view. Remember that this view
		 * needs to exist in your DB, so be sure you've run your createViews.sql
		 * files on your testing DB if you haven't already.
		 * 
		 * The result should be readable and sorted as indicated in the prompt.
		 * 
		 * HINT: You need to match the expected output EXACTLY....I would suggest
		 * you look at the printf method (rather that the simple print of println).
		 * It operates the same in Java as it does in C and will make your code
		 * better.
		 * 
		 */
        try {
            connect_to_db();
            String toppingReportQuery ="SELECT * FROM ToppingPopularity";
            PreparedStatement pst = conn.prepareStatement(toppingReportQuery);
            ResultSet rs = pst.executeQuery();

            //Print Header
            System.out.printf("%-19s %-15s\n", "Topping", "Topping Count");
            System.out.printf("%-19s %-15s\n", "-------", "-------------");

            //Print row
            while (rs.next()) {
                String toppingName = rs.getString("Topping");
                int usedCount = rs.getInt("ToppingCount");

                // Format and print the row
                System.out.printf("%-19s %-15d\n", toppingName, usedCount);
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
	}
	
	public static void printProfitByPizzaReport() throws SQLException, IOException 
	{
		/*
		 * Prints the ProfitByPizza view. Remember that this view
		 * needs to exist in your DB, so be sure you've run your createViews.sql
		 * files on your testing DB if you haven't already.
		 * 
		 * The result should be readable and sorted as indicated in the prompt.
		 * 
		 * HINT: You need to match the expected output EXACTLY....I would suggest
		 * you look at the printf method (rather that the simple print of println).
		 * It operates the same in Java as it does in C and will make your code
		 * better.
		 * 
		 */

        try {
            connect_to_db();
            String profitQuery ="SELECT * FROM ProfitByPizza";
            PreparedStatement pst = conn.prepareStatement(profitQuery);
            ResultSet rs = pst.executeQuery();

            //Print Header
            System.out.printf("%-19s %-19s %-19s %-19s\n", "Pizza Size", "Pizza Crust", "Profit", "Last Order Date");
            System.out.printf("%-19s %-19s %-19s %-19s\n", "----------", "-----------", "------", "---------------");
            //Print row
            while (rs.next()) {
                String Size = rs.getString("Size");
                String Crust = rs.getString("Crust");
                double Profit = rs.getDouble("Profit");
                String OrderMonth = rs.getString("OrderMonth");

                // Format and print the row
                System.out.printf("%-19s %-19s %-19.2f %-19s\n", Size, Crust, Profit, OrderMonth);
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
	}
	
	public static void printProfitByOrderTypeReport() throws SQLException, IOException {
        /*
         * Prints the ProfitByOrderType view. Remember that this view
         * needs to exist in your DB, so be sure you've run your createViews.sql
         * files on your testing DB if you haven't already.
         *
         * The result should be readable and sorted as indicated in the prompt.
         *
         * HINT: You need to match the expected output EXACTLY....I would suggest
         * you look at the printf method (rather that the simple print of println).
         * It operates the same in Java as it does in C and will make your code
         * better.
         *
         */


        try {
            connect_to_db();
            String profitByOrderQuery ="SELECT * FROM ProfitByOrderType";
            PreparedStatement pst = conn.prepareStatement(profitByOrderQuery);
            ResultSet rs = pst.executeQuery();

            //Print Header
            System.out.printf("%-19s %-19s %-19s %-19s %-19s\n", "Customer Type", "Order Month", "Total Order Price", "Total Order Cost", "Profit");
            System.out.printf("%-19s %-19s %-19s %-19s %-19s\n", "-------------", "-----------", "-----------------", "----------------", "------");
            //Print row
            while (rs.next()) {
                String customerType = rs.getString("customerType");
                String OrderMonth = rs.getString("OrderMonth");
                double TotalOrderPrice = rs.getDouble("TotalOrderPrice");
                double TotalOrderCost = rs.getDouble("TotalOrderCost");
                double profit = rs.getDouble("Profit");

                // Format and print the row
                System.out.printf("%-19s %-19s %-19.2f %-19.2f %-19.2f\n", customerType == null ? "" : customerType, OrderMonth, TotalOrderPrice, TotalOrderCost, profit);
            }
        } finally {
            if(conn != null) {
                conn.close();
            }
        }
    }
	
	
	/*
	 * These private methods help get the individual components of an SQL datetime object. 
	 * You're welcome to keep them or remove them....but they are usefull!
	 */
	private static int getYear(String date)// assumes date format 'YYYY-MM-DD HH:mm:ss'
	{
		return Integer.parseInt(date.substring(0,4));
	}
	private static int getMonth(String date)// assumes date format 'YYYY-MM-DD HH:mm:ss'
	{
		return Integer.parseInt(date.substring(5, 7));
	}
	private static int getDay(String date)// assumes date format 'YYYY-MM-DD HH:mm:ss'
	{
		return Integer.parseInt(date.substring(8, 10));
	}

	public static boolean checkDate(int year, int month, int day, String dateOfOrder)
	{
		if(getYear(dateOfOrder) > year)
			return true;
		else if(getYear(dateOfOrder) < year)
			return false;
		else
		{
			if(getMonth(dateOfOrder) > month)
				return true;
			else if(getMonth(dateOfOrder) < month)
				return false;
			else
			{
				if(getDay(dateOfOrder) >= day)
					return true;
				else
					return false;
			}
		}
	}


}