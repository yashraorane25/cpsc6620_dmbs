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

        try{
            connect_to_db();
            if(conn!=null){
                // Inserting into order table
                String orderSQL= "INSERT INTO ordertable ( customer_CustID, ordertable_OrderType, ordertable_OrderDateTime, ordertable_CustPrice, ordertable_BusPrice, ordertable_IsComplete) VALUES (?, ?, ?, ?, ?, ?)";
                PreparedStatement pst= conn.prepareStatement(orderSQL, Statement.RETURN_GENERATED_KEYS);
                if(o.getCustID()!=-1){
                    pst.setInt(1,o.getCustID());
                }
                else{
                    pst.setObject(1,null);
                }
                pst.setString(2, o.getOrderType());
                pst.setString(3, o.getDate());
                pst.setDouble(4, o.getCustPrice());
                pst.setDouble(5, o.getBusPrice());
                pst.setBoolean(6, o.getIsComplete());
                int rowsAdded= pst.executeUpdate();
                ResultSet generatedKeys= pst.getGeneratedKeys();
                int generatedOrderID=-1;
                if(generatedKeys.next()){
                    generatedOrderID=generatedKeys.getInt(1);
                }
                else{
                    throw new SQLException("Failed to retrive generated OrderID");
                }
                // handle order type specific tables
                String orderType= o.getOrderType();
                switch (orderType.toLowerCase()){
                    case "delivery":
                        DeliveryOrder deliveryOrder= (DeliveryOrder) o;
                        String deliverySQL="INSERT INTO delivery (ordertable_OrderID, delivery_HouseNum, delivery_Street, delivery_City, delivery_State, delivery_Zip, delivery_IsDelivered) VALUES (?, ?, ?, ?, ?, ?, ?)";
                        pst= conn.prepareStatement(deliverySQL);
                        String[] addressParts= deliveryOrder.getAddress().split("\t");
                        if(addressParts.length!=5){
                            throw new SQLException("Invalid address format for delivery order: " + deliveryOrder.getAddress());
                        }
                        pst.setInt(1, generatedOrderID);
                        pst.setString(2, addressParts[0]); // House number
                        pst.setString(3, addressParts[1]); // Street
                        pst.setString(4, addressParts[2]); // City
                        pst.setString(5, addressParts[3]); // State
                        pst.setString(6, addressParts[4]); // Zip
                        pst.setBoolean(7, deliveryOrder.getIsComplete());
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

                // add pizzaas and their details
                for (Pizza p:o.getPizzaList()){
                    addPizza(java.sql.Timestamp.valueOf(o.getDate()), generatedOrderID,p);
                }

                // add order discount
                for(Discount d:o.getDiscountList()){
                    String discontQuery="INSERT INTO order_discount (ordertable_OrderID, discount_DiscountID) VALUES (?, ?)";
                    pst= conn.prepareStatement(discontQuery);
                    pst.setInt(1, generatedOrderID);
                    pst.setInt(2, d.getDiscountID());
                    pst.executeUpdate();
                }


            }
        }
        finally {
            if(conn!=null){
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
        try{
            connect_to_db();
            if(conn!=null){
                // insert pizza data
                String pizzaQuery = "INSERT INTO pizza (ordertable_OrderID, pizza_PizzaState, pizza_PizzaDate, pizza_CrustType, pizza_Size, pizza_CustPrice, pizza_BusPrice) VALUES (?, ?, ?, ?, ?, ?, ?)";
                PreparedStatement pst= conn.prepareStatement(pizzaQuery);
                pst.setInt(1, orderID);
                pst.setString(2, p.getPizzaState());
                pst.setString(3, p.getPizzaDate());
                pst.setString(4, p.getCrustType());
                pst.setString(5, p.getSize());
                pst.setDouble(6, p.getCustPrice());
                pst.setDouble(7, p.getBusPrice());
                pst.executeUpdate();
                ResultSet generatedKeys= pst.getGeneratedKeys();
                int generatedPizzaID= -1;
                if(generatedKeys.next()){
                    generatedPizzaID= generatedKeys.getInt(1);
                }
                else{
                    throw new SQLException("Failed to retrive generated PizzaID");
                }
                // add topping for this pizza
                for(Topping t:p.getToppings()){
                    String size=p.getSize();
                    boolean isDouble= t.getDoubled();
                    try{
                        String toppingQuery="INSERT INTO pizza_topping (pizza_PizzaID, topping_TopID, pizza_topping_IsDouble) VALUES (?, ?, ?)";
                        pst=conn.prepareStatement(toppingQuery);
                        pst.setInt(1, generatedPizzaID);
                        pst.setInt(2, t.getTopID());
                        pst.setBoolean(3, isDouble);
                        pst.executeUpdate();
                    } catch (SQLException e) {
                        throw new SQLException("Failed to add topping to Pizza");
                    }
                    double toppingAmt=0;
                    Topping topping= findToppingByName(t.getTopName());
                    switch (size){
                        case "Large":
                            toppingAmt= topping.getLgAMT();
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

                    double quantity= Math.ceil(toppingAmt)*(isDouble ? -2:-1);
                    addToInventory(t.getTopID(),quantity);
                }


                //add pizza discount
                for(Discount di: p.getDiscounts()){
                    try{
                        String discountQuery="INSERT INTO pizza_discount (pizza_PizzaID, discount_DiscountID) VALUES (?, ?)";
                        pst = conn.prepareStatement(discountQuery);
                        pst.setInt(1, generatedPizzaID);
                        pst.setInt(2, di.getDiscountID());
                        pst.executeUpdate();
                    }
                    catch (SQLException e) {
                        throw new SQLException("Failed to add discounts");
                    }
                }
            }

        }finally {
            if(conn!=null){
                conn.close();
            }
        }

        return  p.getPizzaID();
		//return -1;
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
                 String sql = "INSERT INTO customer (customer_FName, customer_LName, customer_PhoneNum) VALUES ( ?, ?, ?)";
                 PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
                 pstmt.setString(1, c.getFName());
                 pstmt.setString(2, c.getLName());
                 pstmt.setString(3, c.getPhone());
                 pstmt.executeUpdate();
                 ResultSet generatedKeys = pstmt.getGeneratedKeys();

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
		 //return -1;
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
            try{
                connect_to_db();
                if(conn!=null){
                    PreparedStatement pstmOrder=null;
                    PreparedStatement pstmPizza=null;
                    PreparedStatement pstmDelivery=null;
                    PreparedStatement pstmPickup=null;
                    switch (newState){
                        case PREPARED:
                            // mark the order as complete
                            String orderSQL="UPDATE ordertable SET ordertable_IsComplete = 1 WHERE ordertable_OrderID = ?";
                            pstmOrder=conn.prepareStatement(orderSQL);
                            pstmOrder.setInt(1, OrderID);
                            pstmOrder.executeUpdate();

                            //mark the piizas in the order as complete
                            String pizzaSQL = "UPDATE pizza SET pizza_PizzaState = 'Completed' WHERE ordertable_OrderID = ?";
                            pstmPizza = conn.prepareStatement(pizzaSQL);
                            pstmPizza.setInt(1, OrderID);
                            pstmPizza.executeUpdate();
                            break;

                        case DELIVERED:
                            // Update delivery status
                            String deliverySQL = "UPDATE delivery SET delivery_IsDelivered = true WHERE ordertable_OrderID = ?";
                            pstmDelivery = conn.prepareStatement(deliverySQL);
                            pstmDelivery.setInt(1, OrderID);
                            pstmDelivery.executeUpdate();
                            break;

                        case PICKEDUP:
                            // Update pickup status
                            String pickupSQL = "UPDATE pickup SET pickup_IsPickedUp = 1 WHERE ordertable_OrderID = ?";
                            pstmPickup = conn.prepareStatement(pickupSQL);
                            pstmPickup.setInt(1, OrderID);
                            pstmPickup.executeUpdate();
                            break;

                        default: throw new IllegalArgumentException("Invalid order state: "+ newState);
                    }
                }
            }
            finally {
                if(conn!=null){
                    conn.close();
                }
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
		//return null;
        ArrayList<Order> orders= new ArrayList<>();

     try{
         connect_to_db();
         if(conn!=null){
             String query = "SELECT ordertable_OrderID, customer_CustID, ordertable_OrderType, ordertable_OrderDateTime, ROUND(ordertable_CustPrice,2) AS ordertable_CustPrice, ROUND(ordertable_BusPrice, 2) AS ordertable_BusPrice, ordertable_IsComplete FROM ordertable WHERE " +
                     "CASE " +
                     "WHEN ? = 1 THEN ordertable_IsComplete = 0 " +
                     "WHEN ? = 2 THEN ordertable_IsComplete = 1 " +
                     "ELSE 1=1 " +
                     "END " +
                     "ORDER BY ordertable_OrderDateTime";

             PreparedStatement pstm= conn.prepareStatement(query);
             pstm.setInt(1, status);
             pstm.setInt(2, status);
             ResultSet rs = pstm.executeQuery();
             while(rs.next()){
                 int orderId = rs.getInt("ordertable_OrderID");
                 int custId = rs.getInt("customer_CustID");
                 String orderType = rs.getString("ordertable_OrderType");
                 String date = rs.getString("ordertable_OrderDateTime");
                 double custPrice = rs.getDouble("ordertable_CustPrice");
                 double busPrice = rs.getDouble("ordertable_BusPrice");
                 boolean isComplete = rs.getBoolean("ordertable_IsComplete");
                 Order order=null;

                 //create apporpriate order type based on orderType
                 switch (orderType){
                     case "delivery":
                         try{
                             String deliQuery= "SELECT * FROM delivery WHERE ordertable_OrderID = ?";
                             PreparedStatement pstDeli= conn.prepareStatement(deliQuery);
                             pstDeli.setInt(1,orderId);
                             ResultSet rsDeli= pstDeli.executeQuery();
                             if(rsDeli.next()){
                                     String HouseNum = rsDeli.getString("delivery_HouseNum");
                                     String Street = rsDeli.getString("delivery_Street");
                                     String City = rsDeli.getString("delivery_City");
                                     String State = rsDeli.getString("delivery_State");
                                     String Zip = rsDeli.getString("delivery_Zip");
                                     boolean isDelivered = rsDeli.getBoolean("delivery_IsDelivered");
                                     String address = HouseNum + "\t" + Street + "\t" + City + "\t" + State + "\t" + Zip;
                                     order =
                                             new DeliveryOrder(orderId, custId, date, custPrice, busPrice, isComplete, isDelivered, address);
                             }
                         } catch (SQLException e) {
                             throw new SQLException("Failed to create delivery order");
                         }
                         break;
                     case "dinein":
                         try{
                             String queryDinein = "SELECT * FROM dinein WHERE ordertable_OrderID = ?";
                             PreparedStatement pstmtDinein = conn.prepareStatement(queryDinein);
                             pstmtDinein.setInt(1, orderId);
                             ResultSet rsDinein = pstmtDinein.executeQuery();
                             if(rsDinein.next()) {
                                 int tableNum = rsDinein.getInt("dinein_TableNum");
                                 order =
                                         new DineinOrder(orderId, custId, date, custPrice, busPrice, isComplete, tableNum);
                             }
                         } catch (SQLException e) {
                             throw new SQLException("Failed to create dinein order ");
                         }
                         break;

                     case "pickup":
                         try{
                             String queryPickup = "SELECT * FROM pickup WHERE ordertable_OrderID = ?";
                             PreparedStatement pstmtPickup = conn.prepareStatement(queryPickup);
                             pstmtPickup.setInt(1, orderId);
                             ResultSet rsPickup = pstmtPickup.executeQuery();
                             if(rsPickup.next()) {
                                 boolean isPickedUp = rsPickup.getBoolean("pickup_IsPickedUp");
                                 order =
                                         new PickupOrder(orderId, custId, date, custPrice, busPrice, isComplete, isPickedUp);
                             }
                         }
                         catch (SQLException e) {
                             throw new SQLException("Failed to create pickup order");
                         }
                         break;

                 }

                 if(order!=null){
                     //add pizzas to the order
                     ArrayList<Pizza> pizzas= getPizzas(order);
                     order.setPizzaList(pizzas);

                     //add discount to the order
                     ArrayList<Discount> discounts= getDiscounts(order);
                     order.setDiscountList(discounts);

                     orders.add(order);
                 }
             }


         }
     }finally {
         if(conn!=null){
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

        Order order=null;
        try{
        connect_to_db();
            if (conn != null) {
                String query = "SELECT * FROM ordertable ORDER BY ordertable_OrderID DESC LIMIT 1;";
                PreparedStatement pstmt = conn.prepareStatement(query);
                ResultSet rs = pstmt.executeQuery();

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
                                //connect_to_db();
                                String queryDel = "SELECT * FROM delivery WHERE ordertable_OrderID = ?";
                                PreparedStatement pstmtDel = conn.prepareStatement(queryDel);
                                pstmtDel.setInt(1, orderId);
                                ResultSet rsDel = pstmtDel.executeQuery();
                                if(rsDel.next()) {
                                    String HouseNum = rsDel.getString("delivery_HouseNum");
                                    String Street = rsDel.getString("delivery_Street");
                                    String City = rsDel.getString("delivery_City");
                                    String State = rsDel.getString("delivery_State");
                                    String Zip = rsDel.getString("delivery_Zip");
                                    boolean isDelivered = rsDel.getBoolean("delivery_IsDelivered");
                                    String address = HouseNum + "\t" + Street + "\t" + City + "\t" + State + "\t" + Zip;
                                    order =
                                            new DeliveryOrder(orderId, custId, date, custPrice, busPrice, isComplete, address, isDelivered);
                                }
                            }
                            catch (SQLException e){
                                throw  new SQLException("");
                            }

                            break;

                        case "dinein":
                            try {
                                //connect_to_db();
                                String queryDinein = "SELECT * FROM dinein WHERE ordertable_OrderID = ?";
                                PreparedStatement pstmtDinein = conn.prepareStatement(queryDinein);
                                pstmtDinein.setInt(1, orderId);
                                ResultSet rsDinein = pstmtDinein.executeQuery();
                                if(rsDinein.next()) {
                                    int tableNum = rsDinein.getInt("dinein_TableNum");
                                    order =
                                            new DineinOrder(orderId, custId, date, custPrice, busPrice, isComplete, tableNum);
                                }
                            }
                            catch (SQLException e){
                                throw  new SQLException("");
                            }
                            break;

                        case "pickup":
                            try {
                                //connect_to_db();
                                String queryPickup = "SELECT * FROM pickup WHERE ordertable_OrderID = ?";
                                PreparedStatement pstmtPickup = conn.prepareStatement(queryPickup);
                                pstmtPickup.setInt(1, orderId);
                                ResultSet rsPickup = pstmtPickup.executeQuery();
                                if(rsPickup.next()) {
                                    boolean isPickedUp = rsPickup.getBoolean("pickup_IsPickedUp");
                                    order =
                                            new PickupOrder(orderId, custId, date, custPrice, busPrice, isComplete, isPickedUp);
                                }
                            }
                            catch (SQLException e){
                                throw  new SQLException("");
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
        }
        finally {
            if(conn!=null){
                conn.close();
            }
        }
        return  order;
	}

	public static ArrayList<Order> getOrdersByDate(String date) throws SQLException, IOException
	 {
		/*
		 * Query the database for ALL the orders placed on a specific date
		 * and return a list of those orders.
		 *  
		 */
		 return null;
	}
		
	public static ArrayList<Discount> getDiscountList() throws SQLException, IOException 
	{
		/* 
		 * Query the database for all the available discounts and 
		 * return them in an arrayList of discounts ordered by discount name.
		 * 
		*/
		return null;
	}

	public static Discount findDiscountByName(String name) throws SQLException, IOException 
	{
		/*
		 * Query the database for a discount using it's name.
		 * If found, then return an OrderDiscount object for the discount.
		 * If it's not found....then return null
		 *  
		 */
		 return null;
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
            String query = "SELECT * FROM customer ORDER BY customer_LName";
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(query);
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
		//return null;
	}

	public static Customer findCustomerByPhone(String phoneNumber)  throws SQLException, IOException 
	{
		/*
		 * Query the database for a customer using a phone number.
		 * If found, then return a Customer object for the customer.
		 * If it's not found....then return null
		 *  
		 */
		 return null;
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
		return null;
	}

	public static Topping findToppingByName(String name) throws SQLException, IOException 
	{
		/*
		 * Query the database for the topping using it's name.
		 * If found, then return a Topping object for the topping.
		 * If it's not found....then return null
		 *  
		 */
		 return null;
	}

	public static ArrayList<Topping> getToppingsOnPizza(Pizza p) throws SQLException, IOException 
	{
		/* 
		 * This method builds an ArrayList of the toppings ON a pizza.
		 * The list can then be added to the Pizza object elsewhere in the
		 */

		return null;	
	}

	public static void addToInventory(int toppingID, double quantity) throws SQLException, IOException 
	{
		/*
		 * Updates the quantity of the topping in the database by the amount specified.
		 * 
		 * */
	}
	
	
	public static ArrayList<Pizza> getPizzas(Order o) throws SQLException, IOException 
	{
		/*
		 * Build an ArrayList of all the Pizzas associated with the Order.
		 * 
		 */
		return null;
	}

	public static ArrayList<Discount> getDiscounts(Order o) throws SQLException, IOException 
	{
		/* 
		 * Build an array list of all the Discounts associted with the Order.
		 * 
		 */

		return null;
	}

	public static ArrayList<Discount> getDiscounts(Pizza p) throws SQLException, IOException 
	{
		/* 
		 * Build an array list of all the Discounts associted with the Pizza.
		 * 
		 */
	
		return null;
	}

	public static double getBaseCustPrice(String size, String crust) throws SQLException, IOException 
	{
		/* 
		 * Query the database fro the base customer price for that size and crust pizza.
		 * 
		*/
		return 0.0;
	}

	public static double getBaseBusPrice(String size, String crust) throws SQLException, IOException 
	{
		/* 
		 * Query the database fro the base business price for that size and crust pizza.
		 * 
		*/
		return 0.0;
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
	}
	
	public static void printProfitByOrderTypeReport() throws SQLException, IOException
	{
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